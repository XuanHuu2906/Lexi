package com.lexi.chat.dto;

import com.lexi.chat.domain.ChatKind;

import java.time.Instant;

public record ChatThreadMutationResponse(
    String id,
    ChatKind kind,
    String title,
    Instant updatedAt
) {
}
