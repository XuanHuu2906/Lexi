package com.lexi.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record ContextAnalyzeResult(
    @NotNull List<@Valid HighlightWord> highlights,
    @NotNull String note
) {
}
