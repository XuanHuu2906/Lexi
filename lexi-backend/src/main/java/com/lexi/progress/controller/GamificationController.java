package com.lexi.progress.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.progress.dto.BadgesResponse;
import com.lexi.progress.dto.StreakStatusResponse;
import com.lexi.progress.service.GamificationService;
import com.lexi.security.jwt.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GamificationController {

  private final GamificationService gamificationService;

  public GamificationController(GamificationService gamificationService) {
    this.gamificationService = gamificationService;
  }

  @GetMapping("/streak")
  public ApiResponse<StreakStatusResponse> streak(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(gamificationService.getStreak(currentUser.userId()));
  }

  @GetMapping("/badges")
  public ApiResponse<BadgesResponse> badges(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(gamificationService.getBadges(currentUser.userId()));
  }
}
