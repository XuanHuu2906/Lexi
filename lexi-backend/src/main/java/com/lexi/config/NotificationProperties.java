package com.lexi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lexi.notifications")
public record NotificationProperties(
    String vapidPublicKey,
    boolean remindersEnabled,
    int backfillWindowMinutes
) {
  public NotificationProperties {
    if (backfillWindowMinutes <= 0) {
      backfillWindowMinutes = 30;
    }
  }
}
