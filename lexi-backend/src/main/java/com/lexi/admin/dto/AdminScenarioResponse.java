package com.lexi.admin.dto;

import com.lexi.conversation.domain.ConversationScenario;
import com.lexi.conversation.domain.ScenarioDifficulty;

import java.time.Instant;
import java.time.ZoneOffset;

public record AdminScenarioResponse(
    String id,
    String name,
    String description,
    String roleHint,
    ScenarioDifficulty difficulty,
    boolean enabled,
    Instant createdAt,
    Instant updatedAt
) {
  public static AdminScenarioResponse from(ConversationScenario s) {
    return new AdminScenarioResponse(
        s.getId(),
        s.getName(),
        s.getDescription(),
        s.getRoleHint(),
        s.getDifficulty(),
        s.isEnabled(),
        s.getCreatedAt().toInstant(ZoneOffset.UTC),
        s.getUpdatedAt().toInstant(ZoneOffset.UTC));
  }
}
