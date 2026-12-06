package com.lexi.words.dto;

import com.lexi.users.domain.CefrLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyWordRequest(
    @NotBlank(message = "term must not be blank")
    @Size(max = 100, message = "term must not exceed 100 characters")
    String term,

    @Size(max = 200, message = "meaning must not exceed 200 characters")
    String meaning,

    CefrLevel level
) {
}
