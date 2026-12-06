package com.lexi.quiz.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.quiz.dto.GenerateQuizRequest;
import com.lexi.quiz.dto.GenerateQuizResponse;
import com.lexi.quiz.dto.LatestQuizResponse;
import com.lexi.quiz.dto.QuizDetailResponse;
import com.lexi.quiz.dto.SaveQuizProgressRequest;
import com.lexi.quiz.dto.SaveQuizProgressResponse;
import com.lexi.quiz.dto.SubmitQuizRequest;
import com.lexi.quiz.dto.SubmitQuizResponse;
import com.lexi.quiz.service.QuizService;
import com.lexi.security.jwt.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/quiz")
public class QuizController {

  private final QuizService quizService;

  public QuizController(QuizService quizService) {
    this.quizService = quizService;
  }

  @PostMapping("/generate")
  public ResponseEntity<ApiResponse<GenerateQuizResponse>> generate(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody(required = false) GenerateQuizRequest request) {
    GenerateQuizResponse result = quizService.generate(currentUser.userId(), request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/submit")
  public ResponseEntity<ApiResponse<SubmitQuizResponse>> submit(
      @AuthenticationPrincipal CurrentUser currentUser,
      @Valid @RequestBody SubmitQuizRequest request) {
    SubmitQuizResponse result = quizService.submit(currentUser.userId(), request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @GetMapping("/latest")
  public ApiResponse<LatestQuizResponse> latest(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(quizService.latest(currentUser.userId()));
  }

  @GetMapping("/{id}")
  public ApiResponse<QuizDetailResponse> get(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id) {
    return ApiResponse.success(quizService.get(currentUser.userId(), id));
  }

  @PatchMapping("/{id}/progress")
  public ApiResponse<SaveQuizProgressResponse> saveProgress(
      @AuthenticationPrincipal CurrentUser currentUser,
      @PathVariable String id,
      @Valid @RequestBody SaveQuizProgressRequest request) {
    return ApiResponse.success(
        quizService.saveProgress(currentUser.userId(), id, request));
  }
}
