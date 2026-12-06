package com.lexi.words.ai;

import jakarta.validation.constraints.NotNull;

public record DictionaryExample(
    @NotNull String en,
    @NotNull String vi
) {
}
