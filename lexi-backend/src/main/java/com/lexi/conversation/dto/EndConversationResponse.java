package com.lexi.conversation.dto;

import com.lexi.conversation.ai.ConversationSummary;

public record EndConversationResponse(
    ConversationSummary summary
) {
}
