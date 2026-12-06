package com.lexi.conversation.dto;

import com.lexi.conversation.domain.ConversationStatus;

public record StartConversationResponse(
    String id,
    String scenario,
    ConversationStatus status,
    String opening
) {
}
