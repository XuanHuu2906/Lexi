package com.lexi.words.dto;

import com.lexi.users.domain.CefrLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LookupWordRequest(
    @NotBlank(message = "term must not be blank")
    @Size(max = 100, message = "term must not exceed 100 characters")
    String term,

    CefrLevel level
) {
}
