package com.lexi.progress.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record StatsOverviewResponse(
    String period,
    int totalWords,
    int mastered,
    int learning,
    @JsonProperty("new") int newWords,
    int retentionRate,
    int reviewsCount,
    int activeDays,
    QuizStats quizzes
) {
  public record QuizStats(
      int count,
      int avgScorePercent
  ) {
  }
}
