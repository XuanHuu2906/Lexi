package com.lexi.skills.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.skills.ai.SkillsAiService;
import com.lexi.skills.dto.DictationFeedbackResult;
import com.lexi.skills.dto.DictationSentencesResult;
import com.lexi.skills.dto.ExplainDictationRequest;
import com.lexi.skills.dto.GenerateDictationRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dictation")
public class DictationController {

  private final SkillsAiService skillsAiService;

  public DictationController(SkillsAiService skillsAiService) {
    this.skillsAiService = skillsAiService;
  }

  @PostMapping("/generate")
  public ResponseEntity<ApiResponse<DictationSentencesResult>> generate(
      @Valid @RequestBody(required = false) GenerateDictationRequest request) {
    DictationSentencesResult result = skillsAiService.generateDictation(
        request != null ? request.level() : null,
        request != null ? request.count() : null,
        request != null ? request.topics() : null);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }

  @PostMapping("/explain")
  public ResponseEntity<ApiResponse<DictationFeedbackResult>> explain(
      @Valid @RequestBody ExplainDictationRequest request) {
    DictationFeedbackResult result = skillsAiService.explainDictation(
        request.reference().trim(),
        request.attempt().trim());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
