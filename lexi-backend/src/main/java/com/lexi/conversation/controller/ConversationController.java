package com.lexi.conversation.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.conversation.ai.ConversationTurnResult;
import com.lexi.conversation.dto.ConversationDetailResponse;
import com.lexi.conversation.dto.ConversationListItemResponse;
import com.lexi.conversation.dto.EndConversationResponse;
import com.lexi.conversation.dto.ReplyConversationRequest;
import com.lexi.conversation.dto.StartConversationRequest;
import com.lexi.conversation.dto.StartConversationResponse;
import com.lexi.conversation.service.ConversationService;
import com.lexi.security.jwt.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/conversation")
public class ConversationController {

  private final ConversationService conversationService;

  public ConversationController(ConversationService conversationService) {
    this.conversationService = conversationService;
  }

  @PostMapping("/start")
  public ResponseEntity<ApiResponse<StartConversationResponse>> start(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody StartConversationRequest request) {
    StartConversationResponse result = conversationService.start(
        currentUser.userId(),
        request.scenario());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/{id}/reply")
  public ResponseEntity<ApiResponse<ConversationTurnResult>> reply(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id,
      @Valid @RequestBody ReplyConversationRequest request) {
    ConversationTurnResult result = conversationService.reply(
        currentUser.userId(),
        id,
        request.message());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/{id}/end")
  public ResponseEntity<ApiResponse<EndConversationResponse>> end(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    EndConversationResponse result = conversationService.end(
        currentUser.userId(),
        id);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @GetMapping
  public ApiResponse<List<ConversationListItemResponse>> list(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(conversationService.list(currentUser.userId()));
  }

  @GetMapping("/{id}")
  public ApiResponse<ConversationDetailResponse> get(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    return ApiResponse.success(conversationService.get(currentUser.userId(), id));
  }
}
