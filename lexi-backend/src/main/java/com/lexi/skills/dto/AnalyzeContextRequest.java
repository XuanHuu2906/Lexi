package com.lexi.skills.dto;

import com.lexi.users.domain.CefrLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalyzeContextRequest(
    @NotBlank(message = "passage must not be blank")
    @Size(max = 5000, message = "passage must not exceed 5000 characters")
    String passage,

    CefrLevel level
) {
}
