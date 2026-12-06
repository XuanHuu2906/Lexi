package com.lexi.notification.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.notification.dto.NotificationListResponse;
import com.lexi.notification.dto.NotificationResponse;
import com.lexi.notification.dto.SubscribePushRequest;
import com.lexi.notification.dto.UnsubscribePushRequest;
import com.lexi.notification.service.NotificationService;
import com.lexi.security.jwt.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

  private final NotificationService notificationService;

  public NotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @GetMapping("/vapid-public-key")
  public ApiResponse<Map<String, Object>> vapidPublicKey() {
    return ApiResponse.success(notificationService.vapidPublicKey());
  }

  @PostMapping("/subscribe")
  public ResponseEntity<ApiResponse<Map<String, Boolean>>> subscribe(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody SubscribePushRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(
            notificationService.subscribe(currentUser.userId(), request)));
  }

  @DeleteMapping("/subscribe")
  public ApiResponse<Map<String, Boolean>> unsubscribe(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody UnsubscribePushRequest request) {
    return ApiResponse.success(
        notificationService.unsubscribe(currentUser.userId(), request.endpoint()));
  }

  @GetMapping
  public ApiResponse<NotificationListResponse> list(
      @AuthenticationPrincipal CurrentUser currentUser,
      @RequestParam(value = "page", defaultValue = "1") int page,
      @RequestParam(value = "limit", defaultValue = "20") int limit) {
    return ApiResponse.success(notificationService.list(currentUser.userId(), page, limit));
  }

  @PatchMapping("/read-all")
  public ApiResponse<Map<String, Integer>> markAllRead(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(notificationService.markAllRead(currentUser.userId()));
  }

  @PatchMapping("/{id}/read")
  public ApiResponse<NotificationResponse> markRead(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    return ApiResponse.success(notificationService.markRead(currentUser.userId(), id));
  }
}
