package com.lexi.smartinput.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClassifyInputResult(
    @NotBlank String type,
    @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double confidence,
    @NotNull String term,
    @NotNull String meaning,
    @NotNull String rule,
    @NotNull String reason
) {
}
