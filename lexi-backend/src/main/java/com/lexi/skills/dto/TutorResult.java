package com.lexi.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record TutorResult(
    @NotBlank String answer,
    @NotNull List<@Valid TutorSavableWord> words,
    @NotNull List<@Valid TutorSavableGrammar> grammar
) {
}
