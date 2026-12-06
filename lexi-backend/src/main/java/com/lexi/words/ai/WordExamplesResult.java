package com.lexi.words.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record WordExamplesResult(
    @NotNull String word,
    @NotNull List<@Valid DictionaryExample> examples
) {
}
