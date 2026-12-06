package com.lexi.notification.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SubscribePushRequest(
    @NotBlank(message = "endpoint must not be blank")
    String endpoint,

    @NotNull(message = "keys must not be null")
    @Valid
    PushKeys keys
) {
  public record PushKeys(
      @NotBlank(message = "p256dh must not be blank")
      String p256dh,

      @NotBlank(message = "auth must not be blank")
      String auth
  ) {
  }
}
