package com.lexi.admin.dto;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.domain.AuditLog;

import java.time.Instant;
import java.time.ZoneOffset;

public record AuditLogResponse(
    String id,
    String adminId,
    String adminEmail,
    AuditAction action,
    String target,
    String reason,
    String before,
    String after,
    Instant createdAt
) {
  public static AuditLogResponse from(AuditLog log) {
    return new AuditLogResponse(
        log.getId(),
        log.getAdmin() != null ? log.getAdmin().getId() : null,
        log.getAdminEmail(),
        log.getAction(),
        log.getTarget(),
        log.getReason(),
        log.getBefore(),
        log.getAfter(),
        log.getCreatedAt().toInstant(ZoneOffset.UTC));
  }
}
