package com.lexi.grammar.ai;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record GrammarPreviewResult(
    @NotNull Boolean isValid,
    @NotNull String title,
    @NotNull String formula,
    @NotNull String explanation,
    @NotNull List<@NotNull String> examples
) {
}
