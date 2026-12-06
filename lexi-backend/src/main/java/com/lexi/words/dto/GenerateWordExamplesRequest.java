package com.lexi.words.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record GenerateWordExamplesRequest(
    @Min(value = 1, message = "count must be at least 1")
    @Max(value = 5, message = "count must not exceed 5")
    Integer count
) {
}
