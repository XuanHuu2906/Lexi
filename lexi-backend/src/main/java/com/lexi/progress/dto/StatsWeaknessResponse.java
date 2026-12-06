package com.lexi.progress.dto;

import java.util.List;

public record StatsWeaknessResponse(
    List<WeakTopic> weakTopics,
    List<WeakWord> weakWords
) {
  public record WeakTopic(
      String topic,
      int reviews,
      int accuracy
  ) {
  }

  public record WeakWord(
      String term,
      String meaning,
      int fails
  ) {
  }
}
