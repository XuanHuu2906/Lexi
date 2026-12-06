package com.lexi.skills.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.skills.ai.SkillsAiService;
import com.lexi.skills.dto.AnalyzeContextRequest;
import com.lexi.skills.dto.ContextAnalyzeResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/context")
public class ContextController {

  private final SkillsAiService skillsAiService;

  public ContextController(SkillsAiService skillsAiService) {
    this.skillsAiService = skillsAiService;
  }

  @PostMapping("/analyze")
  public ResponseEntity<ApiResponse<ContextAnalyzeResult>> analyze(
      @Valid @RequestBody AnalyzeContextRequest request) {
    ContextAnalyzeResult result = skillsAiService.analyzeContext(
        request.passage().trim(),
        request.level());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
