package com.lexi.admin.service;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.domain.AuditLog;
import com.lexi.admin.dto.AuditLogResponse;
import com.lexi.admin.repository.AuditLogRepository;
import com.lexi.common.api.PageResponse;
import com.lexi.security.jwt.CurrentUser;
import com.lexi.users.domain.User;
import com.lexi.users.repository.UserRepository;
import io.github.thibaultmeyer.cuid.CUID;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditService {

  private final AuditLogRepository auditLogRepository;
  private final UserRepository userRepository;
  private final Clock clock;

  public AuditService(
      AuditLogRepository auditLogRepository,
      UserRepository userRepository,
      Clock clock) {
    this.auditLogRepository = auditLogRepository;
    this.userRepository = userRepository;
    this.clock = clock;
  }

  /**
   * Participates in the caller's active transaction (MANDATORY) so admin
   * business mutations and audit writes always commit or roll back atomically.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public AuditLog record(
      CurrentUser actor,
      AuditAction action,
      String target,
      String reason,
      String before,
      String after) {
    User admin = userRepository.getReferenceById(actor.userId());
    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

    AuditLog log = new AuditLog(
        CUID.randomCUID1().toString(),
        admin,
        actor.email(),
        action,
        target,
        reason,
        before,
        after,
        now);
    return auditLogRepository.saveAndFlush(log);
  }

  @Transactional(readOnly = true)
  public PageResponse<AuditLogResponse> list(
      String adminEmail,
      AuditAction action,
      int page,
      int limit) {
    int safePage = Math.max(1, page);
    int safeLimit = Math.max(1, Math.min(100, limit));

    Specification<AuditLog> spec = (root, ignored, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (adminEmail != null && !adminEmail.isBlank()) {
        predicates.add(cb.equal(root.get("adminEmail"), adminEmail.trim()));
      }
      if (action != null) {
        predicates.add(cb.equal(root.get("action"), action));
      }
      return cb.and(predicates.toArray(Predicate[]::new));
    };

    Page<AuditLog> result = auditLogRepository.findAll(
        spec,
        PageRequest.of(safePage - 1, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

    return new PageResponse<>(
        result.getContent().stream().map(AuditLogResponse::from).toList(),
        result.getTotalElements(),
        safePage,
        safeLimit);
  }

  @Transactional(readOnly = true)
  public List<String> distinctAdmins() {
    return auditLogRepository.findDistinctAdminEmails();
  }
}
