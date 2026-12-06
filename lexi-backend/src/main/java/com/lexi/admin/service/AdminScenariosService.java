package com.lexi.admin.service;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.dto.AdminScenarioResponse;
import com.lexi.admin.dto.CreateAdminScenarioRequest;
import com.lexi.admin.dto.UpdateAdminScenarioRequest;
import com.lexi.common.api.PageResponse;
import com.lexi.common.error.ConflictException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.conversation.domain.ConversationScenario;
import com.lexi.conversation.domain.ScenarioDifficulty;
import com.lexi.conversation.repository.ConversationScenarioRepository;
import com.lexi.security.jwt.CurrentUser;
import io.github.thibaultmeyer.cuid.CUID;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AdminScenariosService {

  private final ConversationScenarioRepository scenarioRepository;
  private final AuditService auditService;
  private final Clock clock;

  public AdminScenariosService(
      ConversationScenarioRepository scenarioRepository,
      AuditService auditService,
      Clock clock) {
    this.scenarioRepository = scenarioRepository;
    this.auditService = auditService;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PageResponse<AdminScenarioResponse> list(
      ScenarioDifficulty difficulty,
      String status,
      String search,
      int page,
      int limit) {
    int safePage = Math.max(1, page);
    int safeLimit = Math.max(1, Math.min(100, limit));

    Specification<ConversationScenario> spec = (root, ignored, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (difficulty != null) {
        predicates.add(cb.equal(root.get("difficulty"), difficulty));
      }
      if ("on".equalsIgnoreCase(status)) {
        predicates.add(cb.isTrue(root.get("enabled")));
      } else if ("off".equalsIgnoreCase(status)) {
        predicates.add(cb.isFalse(root.get("enabled")));
      }
      if (search != null && !search.isBlank()) {
        String escaped = search.trim().toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
        String pattern = "%" + escaped + "%";
        predicates.add(cb.or(
            cb.like(cb.lower(root.get("name")), pattern, '\\'),
            cb.like(cb.lower(root.get("description")), pattern, '\\')));
      }
      return cb.and(predicates.toArray(Predicate[]::new));
    };

    Page<ConversationScenario> result = scenarioRepository.findAll(
        spec,
        PageRequest.of(safePage - 1, safeLimit, Sort.by(Sort.Direction.DESC, "updatedAt", "id")));

    return new PageResponse<>(
        result.getContent().stream().map(AdminScenarioResponse::from).toList(),
        result.getTotalElements(),
        safePage,
        safeLimit);
  }

  @Transactional
  public AdminScenarioResponse create(CurrentUser actor, CreateAdminScenarioRequest request) {
    String name = request.name().trim();
    if (scenarioRepository.existsByName(name)) {
      throw new ConflictException("Tình huống \"" + name + "\" đã tồn tại.");
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    ConversationScenario entity = new ConversationScenario(
        CUID.randomCUID1().toString(),
        name,
        request.description().trim(),
        request.roleHint().trim(),
        now);
    entity.changeDifficulty(request.difficulty(), now);

    ConversationScenario saved;
    try {
      saved = scenarioRepository.saveAndFlush(entity);
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Tình huống \"" + name + "\" đã tồn tại.");
    }

    auditService.record(actor, AuditAction.CREATE, "Tình huống: " + name, null, null, null);
    return AdminScenarioResponse.from(saved);
  }

  @Transactional
  public AdminScenarioResponse update(CurrentUser actor, String id, UpdateAdminScenarioRequest request) {
    ConversationScenario existing = scenarioRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tình huống."));

    if (request.name() != null) {
      String newName = request.name().trim();
      if (!newName.equalsIgnoreCase(existing.getName()) && scenarioRepository.existsByName(newName)) {
        throw new ConflictException("Tình huống \"" + newName + "\" đã tồn tại.");
      }
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    existing.updateDetails(
        request.name(),
        request.description(),
        request.roleHint(),
        request.difficulty(),
        now);

    try {
      scenarioRepository.flush();
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Tình huống đã tồn tại.");
    }

    auditService.record(
        actor,
        AuditAction.UPDATE,
        "Tình huống: " + existing.getName(),
        null,
        null,
        null);
    return AdminScenarioResponse.from(existing);
  }

  @Transactional
  public AdminScenarioResponse toggle(CurrentUser actor, String id) {
    ConversationScenario existing = scenarioRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tình huống."));

    boolean wasEnabled = existing.isEnabled();
    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    existing.toggleEnabled(now);

    auditService.record(
        actor,
        AuditAction.TOGGLE,
        "Tình huống: " + existing.getName(),
        null,
        wasEnabled ? "Hiển thị" : "Đã ẩn",
        existing.isEnabled() ? "Hiển thị" : "Đã ẩn");

    return AdminScenarioResponse.from(existing);
  }

  @Transactional
  public AdminScenarioResponse duplicate(CurrentUser actor, String id) {
    ConversationScenario existing = scenarioRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tình huống."));

    String candidate = existing.getName() + " (bản sao)";
    for (int n = 2; scenarioRepository.existsByName(candidate); n++) {
      candidate = existing.getName() + " (bản sao " + n + ")";
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    ConversationScenario copy = new ConversationScenario(
        CUID.randomCUID1().toString(),
        candidate,
        existing.getDescription(),
        existing.getRoleHint(),
        now);
    copy.changeDifficulty(existing.getDifficulty(), now);
    copy.setEnabled(false, now); // duplicates start hidden

    ConversationScenario saved;
    try {
      saved = scenarioRepository.saveAndFlush(copy);
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Tình huống \"" + candidate + "\" đã tồn tại.");
    }

    auditService.record(actor, AuditAction.CREATE, "Tình huống: " + candidate, null, null, null);
    return AdminScenarioResponse.from(saved);
  }

  @Transactional
  public Map<String, Boolean> remove(CurrentUser actor, String id) {
    ConversationScenario existing = scenarioRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tình huống."));

    String name = existing.getName();
    scenarioRepository.delete(existing);
    scenarioRepository.flush();

    auditService.record(actor, AuditAction.DELETE, "Tình huống: " + name, null, null, null);
    return Map.of("deleted", true);
  }
}
