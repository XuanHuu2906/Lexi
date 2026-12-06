package com.lexi.admin.dto;

import com.lexi.users.domain.User;
import com.lexi.users.domain.UserRole;

import java.time.Instant;
import java.time.ZoneOffset;

public record AdminUserResponse(
    String id,
    String email,
    UserRole role,
    Instant createdAt,
    Instant lastActiveAt,
    Instant disabledAt,
    String disabledReason
) {
  public static AdminUserResponse from(User u) {
    return new AdminUserResponse(
        u.getId(),
        u.getEmail(),
        u.getRole(),
        u.getCreatedAt().toInstant(ZoneOffset.UTC),
        u.getLastActiveAt() != null ? u.getLastActiveAt().toInstant(ZoneOffset.UTC) : null,
        u.getDisabledAt() != null ? u.getDisabledAt().toInstant(ZoneOffset.UTC) : null,
        u.getDisabledReason());
  }
}
