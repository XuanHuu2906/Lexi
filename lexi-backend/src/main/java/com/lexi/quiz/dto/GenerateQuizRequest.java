package com.lexi.quiz.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record GenerateQuizRequest(
    @Min(value = 4, message = "count must be at least 4")
    @Max(value = 20, message = "count must not exceed 20")
    Integer count
) {
}
