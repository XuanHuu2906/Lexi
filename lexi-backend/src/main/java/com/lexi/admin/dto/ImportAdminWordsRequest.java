package com.lexi.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ImportAdminWordsRequest(
    @NotBlank(message = "text must not be blank")
    @Size(max = 200_000)
    String text,

    Boolean commit
) {
}
