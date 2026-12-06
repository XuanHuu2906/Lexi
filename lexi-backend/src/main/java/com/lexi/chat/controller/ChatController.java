package com.lexi.chat.controller;

import com.lexi.chat.domain.ChatKind;
import com.lexi.chat.dto.ChatThreadDetailResponse;
import com.lexi.chat.dto.ChatThreadListItemResponse;
import com.lexi.chat.dto.ChatThreadMutationResponse;
import com.lexi.chat.dto.CreateChatThreadRequest;
import com.lexi.chat.dto.DeleteChatThreadResponse;
import com.lexi.chat.dto.UpdateChatThreadRequest;
import com.lexi.chat.service.ChatService;
import com.lexi.common.api.ApiResponse;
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

import java.util.List;

@RestController
@RequestMapping("/chat/threads")
public class ChatController {

  private final ChatService chatService;

  public ChatController(ChatService chatService) {
    this.chatService = chatService;
  }

  @GetMapping
  public ApiResponse<List<ChatThreadListItemResponse>> list(
      @AuthenticationPrincipal CurrentUser currentUser,
      @RequestParam ChatKind kind) {
    return ApiResponse.success(chatService.list(currentUser.userId(), kind));
  }

  @GetMapping("/{id}")
  public ApiResponse<ChatThreadDetailResponse> get(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    return ApiResponse.success(chatService.get(currentUser.userId(), id));
  }

  @PostMapping
  public ResponseEntity<ApiResponse<ChatThreadMutationResponse>> create(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody CreateChatThreadRequest request) {
    ChatThreadMutationResponse result = chatService.create(
        currentUser.userId(),
        request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PatchMapping("/{id}")
  public ApiResponse<ChatThreadMutationResponse> update(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id,
      @Valid @RequestBody UpdateChatThreadRequest request) {
    return ApiResponse.success(
        chatService.update(currentUser.userId(), id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<DeleteChatThreadResponse> remove(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    return ApiResponse.success(chatService.remove(currentUser.userId(), id));
  }
}
