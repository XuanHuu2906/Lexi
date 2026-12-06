package com.lexi.progress.dto;

import java.time.Instant;

public record StreakStatusResponse(
    int currentStreak,
    int longestStreak,
    int streakFreezes,
    Instant lastActiveDate,
    TodayProgress today
) {
  public record TodayProgress(
      int wordsReviewed,
      int dailyGoal,
      boolean goalMet
  ) {
  }
}
