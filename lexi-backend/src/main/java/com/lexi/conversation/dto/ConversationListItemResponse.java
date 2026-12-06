package com.lexi.conversation.dto;

import com.lexi.conversation.domain.ConversationStatus;

import java.time.Instant;

public record ConversationListItemResponse(
    String id,
    String scenario,
    ConversationStatus status,
    Instant createdAt,
    Instant updatedAt
) {
}
