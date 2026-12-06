package com.lexi.skills.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.skills.ai.SkillsAiService;
import com.lexi.skills.dto.AskQuestionRequest;
import com.lexi.skills.dto.GrammarQaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/grammar-qa")
public class GrammarQaController {

  private final SkillsAiService skillsAiService;

  public GrammarQaController(SkillsAiService skillsAiService) {
    this.skillsAiService = skillsAiService;
  }

  @PostMapping("/ask")
  public ResponseEntity<ApiResponse<GrammarQaResponse>> ask(
      @Valid @RequestBody AskQuestionRequest request) {
    String answer = skillsAiService.grammarQa(
        request.history(),
        request.question().trim());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(new GrammarQaResponse(answer)));
  }
}
