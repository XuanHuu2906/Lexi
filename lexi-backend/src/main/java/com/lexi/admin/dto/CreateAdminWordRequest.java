package com.lexi.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAdminWordRequest(
    @NotBlank(message = "word must not be blank")
    @Size(max = 120)
    String word,

    @NotBlank(message = "meaning must not be blank")
    @Size(max = 500)
    String meaning,

    @Size(max = 100)
    String group
) {
}
