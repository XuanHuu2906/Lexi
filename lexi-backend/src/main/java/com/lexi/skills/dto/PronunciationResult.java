package com.lexi.skills.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record PronunciationResult(
    @NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double score,
    @NotNull String transcriptHeard,
    @NotNull List<@NotNull String> mispronounced,
    @NotBlank String feedback
) {
}
