package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TutorSavableWord(
    @NotBlank String term,
    @NotNull String meaning
) {
}
