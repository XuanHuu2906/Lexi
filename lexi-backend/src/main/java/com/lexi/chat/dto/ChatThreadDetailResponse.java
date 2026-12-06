package com.lexi.chat.dto;

import com.lexi.chat.domain.ChatKind;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record ChatThreadDetailResponse(
    String id,
    ChatKind kind,
    String title,
    JsonNode messages,
    Instant createdAt,
    Instant updatedAt
) {
}
