package com.lexi.progress.dto;

import java.time.Instant;
import java.util.List;

public record BadgesResponse(
    List<String> newlyEarned,
    List<BadgeItem> badges
) {
  public record BadgeItem(
      String code,
      String name,
      String description,
      String icon,
      boolean earned,
      Instant earnedAt
  ) {
  }
}
