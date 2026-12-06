package com.lexi.quiz.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record SubmitQuizRequest(
    @NotBlank(message = "quizId must not be blank")
    String quizId,

    @NotNull(message = "answers must not be null")
    List<@Min(value = -1, message = "answer index must be between -1 and 3")
         @Max(value = 3, message = "answer index must be between -1 and 3") Integer> answers
) {
}
