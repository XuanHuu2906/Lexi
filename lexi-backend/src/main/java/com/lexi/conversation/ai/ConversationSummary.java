package com.lexi.conversation.ai;

import jakarta.validation.constraints.NotBlank;

public record ConversationSummary(
    @NotBlank String strengths,
    @NotBlank String weaknesses,
    @NotBlank String overall
) {
}
