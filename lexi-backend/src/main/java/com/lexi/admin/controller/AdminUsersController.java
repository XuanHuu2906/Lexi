package com.lexi.admin.controller;

import com.lexi.admin.dto.AdminUserResponse;
import com.lexi.admin.dto.LockUserRequest;
import com.lexi.admin.service.AdminUsersService;
import com.lexi.common.api.ApiResponse;
import com.lexi.common.api.PageResponse;
import com.lexi.security.jwt.CurrentUser;
import com.lexi.users.domain.UserRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/users")
@PreAuthorize("@roleAuthorization.isAdmin(authentication)")
public class AdminUsersController {

  private final AdminUsersService adminUsersService;

  public AdminUsersController(AdminUsersService adminUsersService) {
    this.adminUsersService = adminUsersService;
  }

  @GetMapping
  public ApiResponse<PageResponse<AdminUserResponse>> list(
      @RequestParam(value = "role", required = false) UserRole role,
      @RequestParam(value = "status", required = false) String status,
      @RequestParam(value = "search", required = false) String search,
      @RequestParam(value = "page", defaultValue = "1") int page,
      @RequestParam(value = "limit", defaultValue = "7") int limit) {
    return ApiResponse.success(adminUsersService.list(role, status, search, page, limit));
  }

  @GetMapping("/{id}")
  public ApiResponse<AdminUserResponse> getOne(@PathVariable String id) {
    return ApiResponse.success(adminUsersService.getOne(id));
  }

  @PostMapping("/{id}/lock")
  public ResponseEntity<ApiResponse<AdminUserResponse>> lock(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @Valid @RequestBody LockUserRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminUsersService.lock(actor, id, request.reason())));
  }

  @PostMapping("/{id}/unlock")
  public ResponseEntity<ApiResponse<AdminUserResponse>> unlock(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @Valid @RequestBody LockUserRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(adminUsersService.unlock(actor, id, request.reason())));
  }
}
