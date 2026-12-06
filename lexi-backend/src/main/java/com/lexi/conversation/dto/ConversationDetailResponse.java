package com.lexi.conversation.dto;

import com.lexi.conversation.ai.ConversationSummary;
import com.lexi.conversation.domain.ConversationStatus;

import java.time.Instant;
import java.util.List;

public record ConversationDetailResponse(
    String id,
    String scenario,
    ConversationStatus status,
    List<TranscriptEntry> transcript,
    ConversationSummary feedback,
    Instant createdAt
) {
}
