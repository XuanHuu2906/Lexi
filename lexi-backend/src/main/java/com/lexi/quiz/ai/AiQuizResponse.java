package com.lexi.quiz.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AiQuizResponse(
    @NotNull @Size(min = 1) List<@Valid AiQuizQuestion> questions
) {
}
