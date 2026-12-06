package com.lexi.smartinput.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.smartinput.dto.ClassifyInputRequest;
import com.lexi.smartinput.dto.ClassifyInputResult;
import com.lexi.smartinput.service.SmartInputAiService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/smart-input")
public class SmartInputController {

  private final SmartInputAiService smartInputAiService;

  public SmartInputController(SmartInputAiService smartInputAiService) {
    this.smartInputAiService = smartInputAiService;
  }

  @PostMapping("/classify")
  public ResponseEntity<ApiResponse<ClassifyInputResult>> classify(
      @Valid @RequestBody ClassifyInputRequest request) {
    ClassifyInputResult result = smartInputAiService.classify(request.text().trim());
    return ResponseEntity
        .status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
