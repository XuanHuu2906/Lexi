package com.lexi.conversation.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ConversationTurnResult(
    @NotBlank String reply,
    @NotNull String feedback,
    @NotNull String suggestion
) {
}
