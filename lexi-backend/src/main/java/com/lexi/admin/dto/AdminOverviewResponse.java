package com.lexi.admin.dto;

public record AdminOverviewResponse(
    long totalUsers,
    long activeUsers,
    long totalWords,
    long totalScenarios,
    long lockedUsers
) {
}
