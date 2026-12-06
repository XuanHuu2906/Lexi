package com.lexi.words.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuickAddWordRequest(
    @NotBlank(message = "text must not be blank")
    @Size(max = 300, message = "text must not exceed 300 characters")
    String text,

    String topic
) {
}
