package com.lexi.grammar.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record GrammarExamplesResult(
    @NotNull List<@NotBlank String> examples
) {
}
