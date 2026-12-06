package com.lexi.skills.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.skills.ai.SkillsAiService;
import com.lexi.skills.dto.GradeWritingRequest;
import com.lexi.skills.dto.WritingGradeResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/writing")
public class WritingController {

  private final SkillsAiService skillsAiService;

  public WritingController(SkillsAiService skillsAiService) {
    this.skillsAiService = skillsAiService;
  }

  @PostMapping("/grade")
  public ResponseEntity<ApiResponse<WritingGradeResult>> grade(
      @Valid @RequestBody GradeWritingRequest request) {
    WritingGradeResult result = skillsAiService.gradeWriting(request.text().trim());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
