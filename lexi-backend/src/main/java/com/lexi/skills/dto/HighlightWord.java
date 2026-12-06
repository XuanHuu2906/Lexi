package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record HighlightWord(
    @NotBlank String word,
    @NotNull String meaning,
    @NotNull String reason
) {
}
