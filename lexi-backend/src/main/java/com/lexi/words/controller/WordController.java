package com.lexi.words.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.common.api.PageResponse;
import com.lexi.security.jwt.CurrentUser;
import com.lexi.words.ai.DictionaryResult;
import com.lexi.words.ai.VocabVerifyResult;
import com.lexi.words.dto.CreateWordRequest;
import com.lexi.words.dto.DeleteWordResponse;
import com.lexi.words.dto.GenerateWordExamplesRequest;
import com.lexi.words.dto.GenerateWordExamplesResponse;
import com.lexi.words.dto.ListWordsQuery;
import com.lexi.words.dto.LookupBatchRequest;
import com.lexi.words.dto.LookupBatchResponse;
import com.lexi.words.dto.LookupWordRequest;
import com.lexi.words.dto.QuickAddWordRequest;
import com.lexi.words.dto.QuickAddWordResponse;
import com.lexi.words.dto.VerifyWordRequest;
import com.lexi.words.dto.WordDetailResponse;
import com.lexi.words.dto.WordResponse;
import com.lexi.words.service.WordAiWorkflowService;
import com.lexi.words.service.WordService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/words")
public class WordController {

  private final WordService wordService;
  private final WordAiWorkflowService wordAiWorkflowService;

  public WordController(
      WordService wordService,
      WordAiWorkflowService wordAiWorkflowService) {
    this.wordService = wordService;
    this.wordAiWorkflowService = wordAiWorkflowService;
  }

  @PostMapping("/lookup")
  public ResponseEntity<ApiResponse<DictionaryResult>> lookup(
      @Valid @RequestBody LookupWordRequest request) {
    DictionaryResult result = wordAiWorkflowService.lookup(request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/lookup-batch")
  public ResponseEntity<ApiResponse<LookupBatchResponse>> lookupBatch(
      @Valid @RequestBody LookupBatchRequest request) {
    LookupBatchResponse result = wordAiWorkflowService.lookupBatch(request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/verify")
  public ResponseEntity<ApiResponse<VocabVerifyResult>> verify(
      @Valid @RequestBody VerifyWordRequest request) {
    VocabVerifyResult result = wordAiWorkflowService.verify(request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/quick-add")
  public ResponseEntity<ApiResponse<QuickAddWordResponse>> quickAdd(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody QuickAddWordRequest request) {
    QuickAddWordResponse result = wordAiWorkflowService.quickAdd(
        currentUser.userId(),
        request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping
  public ResponseEntity<ApiResponse<WordResponse>> create(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody CreateWordRequest request) {
    WordResponse word = wordService.create(
        currentUser.userId(),
        request);

    return ResponseEntity
        .status(HttpStatus.CREATED)
        .body(ApiResponse.success(word));
  }

  @GetMapping
  public ResponseEntity<ApiResponse<PageResponse<WordResponse>>> list(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @ModelAttribute ListWordsQuery query) {
    PageResponse<WordResponse> result = wordService.list(
        currentUser.userId(),
        query);

    return ResponseEntity.ok(
        ApiResponse.success(result));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ApiResponse<WordDetailResponse>> getOne(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    WordDetailResponse result = wordService.getOne(
        currentUser.userId(),
        id);

    return ResponseEntity.ok(
        ApiResponse.success(result));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<ApiResponse<DeleteWordResponse>> remove(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    DeleteWordResponse result = wordService.remove(
        currentUser.userId(),
        id);

    return ResponseEntity.ok(
        ApiResponse.success(result));
  }

  @PostMapping("/{id}/examples")
  public ResponseEntity<ApiResponse<GenerateWordExamplesResponse>> generateExamples(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id,
      @Valid @RequestBody(required = false) GenerateWordExamplesRequest request) {
    GenerateWordExamplesResponse result = wordAiWorkflowService.generateExamples(
        currentUser.userId(),
        id,
        request);

    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
