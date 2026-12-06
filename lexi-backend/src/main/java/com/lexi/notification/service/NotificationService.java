package com.lexi.notification.service;

import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.config.NotificationProperties;
import com.lexi.notification.domain.Notification;
import com.lexi.notification.domain.PushSubscription;
import com.lexi.notification.dto.NotificationListResponse;
import com.lexi.notification.dto.NotificationResponse;
import com.lexi.notification.dto.SubscribePushRequest;
import com.lexi.notification.repository.NotificationRepository;
import com.lexi.notification.repository.PushSubscriptionRepository;
import com.lexi.users.domain.User;
import com.lexi.users.repository.UserRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

  private final NotificationRepository notificationRepository;
  private final PushSubscriptionRepository pushSubscriptionRepository;
  private final UserRepository userRepository;
  private final NotificationProperties properties;
  private final Clock clock;

  public NotificationService(
      NotificationRepository notificationRepository,
      PushSubscriptionRepository pushSubscriptionRepository,
      UserRepository userRepository,
      NotificationProperties properties,
      Clock clock) {
    this.notificationRepository = notificationRepository;
    this.pushSubscriptionRepository = pushSubscriptionRepository;
    this.userRepository = userRepository;
    this.properties = properties;
    this.clock = clock;
  }

  public Map<String, Object> vapidPublicKey() {
    String key = (properties.vapidPublicKey() != null && !properties.vapidPublicKey().isBlank())
        ? properties.vapidPublicKey()
        : null;
    java.util.Map<String, Object> result = new java.util.HashMap<>();
    result.put("publicKey", key);
    return result;
  }

  @Transactional
  public Map<String, Boolean> subscribe(String userId, SubscribePushRequest request) {
    String endpoint = PushEndpointValidator.validate(request.endpoint());
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));

    pushSubscriptionRepository.findByEndpoint(endpoint)
        .ifPresentOrElse(
            existing -> existing.reassign(user, request.keys().p256dh(), request.keys().auth()),
            () -> {
              LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
              pushSubscriptionRepository.save(new PushSubscription(
                  CUID.randomCUID1().toString(),
                  user,
                  endpoint,
                  request.keys().p256dh(),
                  request.keys().auth(),
                  now));
            });

    return Map.of("subscribed", true);
  }

  @Transactional
  public Map<String, Boolean> unsubscribe(String userId, String endpoint) {
    pushSubscriptionRepository.deleteByUser_IdAndEndpoint(userId, endpoint.trim());
    return Map.of("unsubscribed", true);
  }

  @Transactional(readOnly = true)
  public NotificationListResponse list(String userId, int page, int limit) {
    int safePage = Math.max(1, page);
    int safeLimit = Math.max(1, Math.min(100, limit));

    Page<Notification> result = notificationRepository
        .findAllByUser_IdOrderBySentAtDescIdDesc(userId, PageRequest.of(safePage - 1, safeLimit));
    long unread = notificationRepository.countByUser_IdAndReadFalse(userId);

    List<NotificationResponse> items = result.getContent()
        .stream()
        .map(NotificationResponse::from)
        .toList();

    return new NotificationListResponse(
        items,
        result.getTotalElements(),
        unread,
        safePage,
        safeLimit);
  }

  @Transactional
  public NotificationResponse markRead(String userId, String id) {
    Notification notification = notificationRepository.findByIdAndUser_Id(id, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
    notification.markRead();
    return NotificationResponse.from(notification);
  }

  @Transactional
  public Map<String, Integer> markAllRead(String userId) {
    int updated = notificationRepository.markAllReadByUserId(userId);
    return Map.of("updated", updated);
  }
}
