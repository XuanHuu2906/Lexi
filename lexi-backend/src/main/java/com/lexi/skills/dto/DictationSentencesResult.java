package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DictationSentencesResult(
    @NotNull @Size(min = 1) List<@NotBlank String> sentences
) {
}
