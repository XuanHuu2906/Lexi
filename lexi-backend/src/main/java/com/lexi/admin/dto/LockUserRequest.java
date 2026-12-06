package com.lexi.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LockUserRequest(
    @NotBlank(message = "reason must not be blank")
    @Size(max = 500, message = "reason must not exceed 500 characters")
    String reason
) {
}
