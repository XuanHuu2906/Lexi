package com.lexi.progress.controller;

import com.lexi.common.api.ApiResponse;
import com.lexi.progress.dto.StatsOverviewResponse;
import com.lexi.progress.dto.StatsWeaknessResponse;
import com.lexi.progress.service.StatsService;
import com.lexi.security.jwt.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stats")
public class StatsController {

  private final StatsService statsService;

  public StatsController(StatsService statsService) {
    this.statsService = statsService;
  }

  @GetMapping("/overview")
  public ApiResponse<StatsOverviewResponse> overview(
      @AuthenticationPrincipal CurrentUser currentUser,
      @RequestParam(value = "period", required = false) String period) {
    return ApiResponse.success(statsService.overview(currentUser.userId(), period));
  }

  @GetMapping("/weakness")
  public ApiResponse<StatsWeaknessResponse> weakness(
      @AuthenticationPrincipal CurrentUser currentUser) {
    return ApiResponse.success(statsService.weakness(currentUser.userId()));
  }
}
