package com.lexi.admin.controller;

import com.lexi.admin.dto.AdminWordResponse;
import com.lexi.admin.dto.CreateAdminWordRequest;
import com.lexi.admin.dto.ExportAdminWordsResponse;
import com.lexi.admin.dto.ImportAdminWordsRequest;
import com.lexi.admin.dto.ImportAdminWordsResponse;
import com.lexi.admin.dto.UpdateAdminWordRequest;
import com.lexi.admin.service.AdminWordsService;
import com.lexi.common.api.ApiResponse;
import com.lexi.common.api.PageResponse;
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
@RequestMapping("/admin/words")
@PreAuthorize("@roleAuthorization.isAdmin(authentication)")
public class AdminWordsController {

  private final AdminWordsService adminWordsService;

  public AdminWordsController(AdminWordsService adminWordsService) {
    this.adminWordsService = adminWordsService;
  }

  @GetMapping
  public ApiResponse<PageResponse<AdminWordResponse>> list(
      @RequestParam(value = "group", required = false) String group,
      @RequestParam(value = "search", required = false) String search,
      @RequestParam(value = "page", defaultValue = "1") int page,
      @RequestParam(value = "limit", defaultValue = "7") int limit) {
    return ApiResponse.success(adminWordsService.list(group, search, page, limit));
  }

  @PostMapping
  public ResponseEntity<ApiResponse<AdminWordResponse>> create(
      @AuthenticationPrincipal CurrentUser actor,
      @Valid @RequestBody CreateAdminWordRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminWordsService.create(actor, request)));
  }

  @PostMapping("/import")
  public ResponseEntity<ApiResponse<ImportAdminWordsResponse>> importWords(
      @AuthenticationPrincipal CurrentUser actor,
      @Valid @RequestBody ImportAdminWordsRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminWordsService.importWords(actor, request)));
  }

  @GetMapping("/export")
  public ApiResponse<ExportAdminWordsResponse> exportWords(
      @AuthenticationPrincipal CurrentUser actor) {
    return ApiResponse.success(adminWordsService.exportWords(actor));
  }

  @PatchMapping("/{id}")
  public ApiResponse<AdminWordResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @Valid @RequestBody UpdateAdminWordRequest request) {
    return ApiResponse.success(adminWordsService.update(actor, id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Map<String, Boolean>> remove(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id) {
    return ApiResponse.success(adminWordsService.remove(actor, id));
  }
}
