package com.lexi.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record WritingGradeResult(
    @NotNull String correctedText,
    @NotNull List<@Valid WritingIssue> issues,
    @NotNull String overallComment,
    @NotNull @DecimalMin("0.0") @DecimalMax("10.0") Double score
) {
}
