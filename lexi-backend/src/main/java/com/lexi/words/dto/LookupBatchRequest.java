package com.lexi.words.dto;

import com.lexi.users.domain.CefrLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LookupBatchRequest(
    @NotBlank(message = "text must not be blank")
    @Size(max = 500, message = "text must not exceed 500 characters")
    String text,

    CefrLevel level
) {
}
