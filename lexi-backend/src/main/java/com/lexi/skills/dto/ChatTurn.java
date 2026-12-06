package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ChatTurn(
    @NotBlank(message = "role must not be blank")
    @Pattern(regexp = "user|assistant", message = "role must be 'user' or 'assistant'")
    String role,

    @NotNull(message = "content must not be null")
    String content
) {
}
