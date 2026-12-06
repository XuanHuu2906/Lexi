package com.lexi.admin.controller;

import com.lexi.admin.dto.AdminScenarioResponse;
import com.lexi.admin.dto.CreateAdminScenarioRequest;
import com.lexi.admin.dto.UpdateAdminScenarioRequest;
import com.lexi.admin.service.AdminScenariosService;
import com.lexi.common.api.ApiResponse;
import com.lexi.common.api.PageResponse;
import com.lexi.conversation.domain.ScenarioDifficulty;
import com.lexi.security.jwt.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/admin/scenarios")
@PreAuthorize("@roleAuthorization.isAdmin(authentication)")
public class AdminScenariosController {

  private final AdminScenariosService adminScenariosService;

  public AdminScenariosController(AdminScenariosService adminScenariosService) {
    this.adminScenariosService = adminScenariosService;
  }

  @GetMapping
  public ApiResponse<PageResponse<AdminScenarioResponse>> list(
      @RequestParam(value = "difficulty", required = false) ScenarioDifficulty difficulty,
      @RequestParam(value = "status", required = false) String status,
      @RequestParam(value = "search", required = false) String search,
      @RequestParam(value = "page", defaultValue = "1") int page,
      @RequestParam(value = "limit", defaultValue = "7") int limit) {
    return ApiResponse.success(
        adminScenariosService.list(difficulty, status, search, page, limit));
  }

  @PostMapping
  public ResponseEntity<ApiResponse<AdminScenarioResponse>> create(
      @AuthenticationPrincipal CurrentUser actor,
      @Valid @RequestBody CreateAdminScenarioRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminScenariosService.create(actor, request)));
  }

  @PatchMapping("/{id}")
  public ApiResponse<AdminScenarioResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @Valid @RequestBody UpdateAdminScenarioRequest request) {
    return ApiResponse.success(adminScenariosService.update(actor, id, request));
  }

  @PostMapping("/{id}/toggle")
  public ResponseEntity<ApiResponse<AdminScenarioResponse>> toggle(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminScenariosService.toggle(actor, id)));
  }

  @PostMapping("/{id}/duplicate")
  public ResponseEntity<ApiResponse<AdminScenarioResponse>> duplicate(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminScenariosService.duplicate(actor, id)));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Map<String, Boolean>> remove(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id) {
    return ApiResponse.success(adminScenariosService.remove(actor, id));
  }
}
