package com.lexi.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GradeWritingRequest(
    @NotBlank(message = "text must not be blank")
    @Size(max = 5000, message = "text must not exceed 5000 characters")
    String text
) {
}
