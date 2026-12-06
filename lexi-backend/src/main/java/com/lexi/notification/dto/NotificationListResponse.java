package com.lexi.notification.dto;

import java.util.List;

public record NotificationListResponse(
    List<NotificationResponse> items,
    long total,
    long unread,
    int page,
    int limit
) {
}
