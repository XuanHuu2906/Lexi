package com.lexi.skills.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.common.error.BadRequestException;
import com.lexi.common.error.ServiceUnavailableException;
import com.lexi.skills.ai.SkillsAiService;
import com.lexi.skills.dto.PronunciationResult;
import com.lexi.skills.pronunciation.AzureAssessment;
import com.lexi.skills.pronunciation.PronunciationAssessor;
import com.lexi.skills.pronunciation.WavParser;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/pronunciation")
public class PronunciationController {

  private final SkillsAiService skillsAiService;
  private final PronunciationAssessor pronunciationAssessor;

  public PronunciationController(
      SkillsAiService skillsAiService,
      PronunciationAssessor pronunciationAssessor) {
    this.skillsAiService = skillsAiService;
    this.pronunciationAssessor = pronunciationAssessor;
  }

  @PostMapping(
      value = "/score",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<PronunciationResult>> score(
      @RequestPart(value = "audio", required = false) MultipartFile audio,
      @RequestParam("referenceText") String referenceText,
      @RequestParam(value = "recognizedText", required = false) String recognizedText) throws IOException {

    if (referenceText == null || referenceText.isBlank() || referenceText.length() > 1000) {
      throw new BadRequestException("referenceText must be between 1 and 1000 characters");
    }

    if (audio != null && !audio.isEmpty()) {
      if (audio.getSize() > WavParser.MAX_WAV_BYTES) {
        throw new BadRequestException("Audio file exceeds maximum allowed size (5 MiB)");
      }
      if (!pronunciationAssessor.isConfigured()) {
        throw new ServiceUnavailableException(
            "Azure pronunciation assessment is not configured");
      }
      AzureAssessment assessment = pronunciationAssessor.assess(
          audio.getBytes(),
          referenceText.trim());
      PronunciationResult result = skillsAiService.scorePronunciationFromAzure(
          referenceText.trim(),
          assessment);
      return ResponseEntity.status(HttpStatus.CREATED)
          .body(ApiResponse.success(result));
    }

    if (recognizedText == null || recognizedText.isBlank()) {
      throw new BadRequestException("Provide an audio recording or recognizedText");
    }
    if (recognizedText.length() > 1000) {
      throw new BadRequestException("recognizedText must not exceed 1000 characters");
    }

    PronunciationResult result = skillsAiService.scorePronunciationText(
        referenceText.trim(),
        recognizedText.trim());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(result));
  }
}
