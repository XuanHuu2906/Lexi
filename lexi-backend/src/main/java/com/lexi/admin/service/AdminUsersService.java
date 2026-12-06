package com.lexi.admin.service;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.dto.AdminUserResponse;
import com.lexi.common.api.PageResponse;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.security.jwt.CurrentUser;
import com.lexi.users.domain.User;
import com.lexi.users.domain.UserRole;
import com.lexi.users.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AdminUsersService {

  private final UserRepository userRepository;
  private final AuditService auditService;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public AdminUsersService(
      UserRepository userRepository,
      AuditService auditService,
      JdbcTemplate jdbcTemplate,
      Clock clock) {
    this.userRepository = userRepository;
    this.auditService = auditService;
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PageResponse<AdminUserResponse> list(
      UserRole role,
      String status,
      String search,
      int page,
      int limit) {
    int safePage = Math.max(1, page);
    int safeLimit = Math.max(1, Math.min(100, limit));

    Specification<User> spec = (root, ignored, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (role != null) {
        predicates.add(cb.equal(root.get("role"), role));
      }
      if ("active".equalsIgnoreCase(status)) {
        predicates.add(cb.isNull(root.get("disabledAt")));
      } else if ("locked".equalsIgnoreCase(status)) {
        predicates.add(cb.isNotNull(root.get("disabledAt")));
      }
      if (search != null && !search.isBlank()) {
        String escaped = search.trim().toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
        predicates.add(cb.like(cb.lower(root.get("email")), "%" + escaped + "%", '\\'));
      }
      return cb.and(predicates.toArray(Predicate[]::new));
    };

    Page<User> result = userRepository.findAll(
        spec,
        PageRequest.of(safePage - 1, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

    return new PageResponse<>(
        result.getContent().stream().map(AdminUserResponse::from).toList(),
        result.getTotalElements(),
        safePage,
        safeLimit);
  }

  @Transactional(readOnly = true)
  public AdminUserResponse getOne(String id) {
    User user = userRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng."));
    return AdminUserResponse.from(user);
  }

  @Transactional
  public AdminUserResponse lock(CurrentUser actor, String id, String reason) {
    if (id.equals(actor.userId())) {
      throw new AccessDeniedException("Không thể tự khóa tài khoản của bạn.");
    }

    User user = userRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng."));

    if (user.getDisabledAt() != null) {
      return AdminUserResponse.from(user); // idempotent
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    String cleanReason = reason.trim();
    user.lockAccount(cleanReason, now);

    // Revoke all active refresh tokens immediately in the same transaction
    jdbcTemplate.update(
        """
            UPDATE refresh_tokens
            SET "revokedAt" = ?
            WHERE "userId" = ?
              AND "revokedAt" IS NULL
            """,
        Timestamp.valueOf(now),
        id);

    auditService.record(
        actor,
        AuditAction.LOCK,
        "Người dùng: " + user.getEmail(),
        cleanReason,
        "active",
        "locked");

    return AdminUserResponse.from(user);
  }

  @Transactional
  public AdminUserResponse unlock(CurrentUser actor, String id, String reason) {
    User user = userRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng."));

    if (user.getDisabledAt() == null) {
      return AdminUserResponse.from(user); // idempotent
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    String cleanReason = reason.trim();
    user.unlockAccount(now);

    auditService.record(
        actor,
        AuditAction.UNLOCK,
        "Người dùng: " + user.getEmail(),
        cleanReason,
        "locked",
        "active");

    return AdminUserResponse.from(user);
  }
}
