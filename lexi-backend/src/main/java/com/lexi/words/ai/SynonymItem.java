package com.lexi.words.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SynonymItem(
    @NotBlank String word,
    @NotNull String meaning
) {
}
