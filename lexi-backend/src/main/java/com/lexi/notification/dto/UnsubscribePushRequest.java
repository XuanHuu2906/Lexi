package com.lexi.notification.dto;

import jakarta.validation.constraints.NotBlank;

public record UnsubscribePushRequest(
    @NotBlank(message = "endpoint must not be blank")
    String endpoint
) {
}
