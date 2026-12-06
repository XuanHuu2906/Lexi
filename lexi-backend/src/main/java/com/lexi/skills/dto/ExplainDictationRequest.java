package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExplainDictationRequest(
    @NotBlank(message = "reference must not be blank")
    @Size(max = 500, message = "reference must not exceed 500 characters")
    String reference,

    @NotBlank(message = "attempt must not be blank")
    @Size(max = 500, message = "attempt must not exceed 500 characters")
    String attempt
) {
}
