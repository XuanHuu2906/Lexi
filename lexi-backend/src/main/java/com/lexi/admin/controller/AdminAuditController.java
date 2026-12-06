package com.lexi.admin.controller;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.dto.AuditLogResponse;
import com.lexi.admin.service.AuditService;
import com.lexi.common.api.ApiResponse;
import com.lexi.common.api.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/audit")
@PreAuthorize("@roleAuthorization.isAdmin(authentication)")
public class AdminAuditController {

  private final AuditService auditService;

  public AdminAuditController(AuditService auditService) {
    this.auditService = auditService;
  }

  @GetMapping
  public ApiResponse<PageResponse<AuditLogResponse>> list(
      @RequestParam(value = "admin", required = false) String admin,
      @RequestParam(value = "action", required = false) AuditAction action,
      @RequestParam(value = "page", defaultValue = "1") int page,
      @RequestParam(value = "limit", defaultValue = "20") int limit) {
    return ApiResponse.success(auditService.list(admin, action, page, limit));
  }

  @GetMapping("/admins")
  public ApiResponse<List<String>> admins() {
    return ApiResponse.success(auditService.distinctAdmins());
  }
}
