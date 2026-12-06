package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;

public record DictationFeedbackResult(
    @NotBlank String feedback
) {
}
