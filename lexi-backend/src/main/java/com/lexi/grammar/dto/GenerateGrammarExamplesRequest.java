package com.lexi.grammar.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record GenerateGrammarExamplesRequest(
    @Min(value = 1, message = "count must be at least 1")
    @Max(value = 5, message = "count must not exceed 5")
    Integer count
) {
}
