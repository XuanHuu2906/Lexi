package com.lexi.admin.controller;

import com.lexi.admin.dto.AdminOverviewResponse;
import com.lexi.admin.service.AdminStatsService;
import com.lexi.common.api.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@PreAuthorize("@roleAuthorization.isAdmin(authentication)")
public class AdminStatsController {

  private final AdminStatsService adminStatsService;

  public AdminStatsController(AdminStatsService adminStatsService) {
    this.adminStatsService = adminStatsService;
  }

  @GetMapping("/overview")
  public ApiResponse<AdminOverviewResponse> overview() {
    return ApiResponse.success(adminStatsService.overview());
  }
}
