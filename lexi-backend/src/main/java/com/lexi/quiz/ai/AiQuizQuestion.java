package com.lexi.quiz.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AiQuizQuestion(
    @NotBlank String term,
    @NotBlank String question,
    @NotNull @Size(min = 4, max = 4) List<@NotBlank String> options,
    @NotNull @Min(0) @Max(3) Integer answerIndex,
    @NotBlank String explanation
) {
}
