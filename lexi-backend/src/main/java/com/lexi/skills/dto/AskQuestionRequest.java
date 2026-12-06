package com.lexi.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AskQuestionRequest(
    @Size(max = 50, message = "history must not exceed 50 turns")
    List<@Valid ChatTurn> history,

    @NotBlank(message = "question must not be blank")
    @Size(max = 1000, message = "question must not exceed 1000 characters")
    String question
) {
}
