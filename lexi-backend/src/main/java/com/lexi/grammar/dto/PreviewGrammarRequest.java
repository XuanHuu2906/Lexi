package com.lexi.grammar.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PreviewGrammarRequest(
    @NotBlank(message = "rule must not be blank")
    @Size(max = 4000, message = "rule must not exceed 4000 characters")
    String rule
) {
}
