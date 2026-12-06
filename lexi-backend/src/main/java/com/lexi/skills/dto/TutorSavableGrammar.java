package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;

public record TutorSavableGrammar(
    @NotBlank String title,
    @NotBlank String rule
) {
}
