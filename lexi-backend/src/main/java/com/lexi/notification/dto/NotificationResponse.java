package com.lexi.notification.dto;

import com.lexi.notification.domain.Notification;
import com.lexi.notification.domain.NotificationType;

import java.time.Instant;
import java.time.ZoneOffset;

public record NotificationResponse(
    String id,
    String content,
    NotificationType type,
    boolean read,
    Instant sentAt
) {
  public static NotificationResponse from(Notification n) {
    return new NotificationResponse(
        n.getId(),
        n.getContent(),
        n.getType(),
        n.isRead(),
        n.getSentAt().toInstant(ZoneOffset.UTC));
  }
}
