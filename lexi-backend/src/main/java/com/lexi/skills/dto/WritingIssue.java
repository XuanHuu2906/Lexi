package com.lexi.skills.dto;

import jakarta.validation.constraints.NotNull;

public record WritingIssue(
    @NotNull String original,
    @NotNull String correction,
    @NotNull String explanation,
    @NotNull String type
) {
}
