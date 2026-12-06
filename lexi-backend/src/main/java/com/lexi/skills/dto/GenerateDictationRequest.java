package com.lexi.skills.dto;

import com.lexi.users.domain.CefrLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record GenerateDictationRequest(
    CefrLevel level,

    @Min(value = 1, message = "count must be at least 1")
    @Max(value = 20, message = "count must not exceed 20")
    Integer count,

    @Size(max = 20, message = "topics must not exceed 20 items")
    List<@NotBlank String> topics
) {
}
