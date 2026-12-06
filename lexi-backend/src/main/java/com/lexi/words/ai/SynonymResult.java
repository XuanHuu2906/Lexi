package com.lexi.words.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record SynonymResult(
    @NotNull String word,
    @NotNull List<@Valid SynonymItem> synonyms
) {
}
