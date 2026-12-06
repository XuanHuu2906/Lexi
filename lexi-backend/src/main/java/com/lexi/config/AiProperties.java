package com.lexi.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "lexi.ai")
public record AiProperties(

    String adapter,

    String apiKey,

    @NotBlank String baseUrl,

    @NotBlank String model,

    Duration connectTimeout,

    @NotNull Duration timeout,

    @Min(0) int maxRetries

) {
  public AiProperties {
    if (adapter == null || adapter.isBlank()) {
      adapter = "fake";
    }
    if (connectTimeout == null) {
      connectTimeout = Duration.ofSeconds(5);
    }
  }

  public boolean isConfigured() {
    return apiKey != null && !apiKey.isBlank() && !apiKey.equals("fake-dev-key");
  }

  @Override
  public String toString() {
    return "AiProperties["
        + "adapter=" + adapter
        + ", apiKey=" + (isConfigured() ? "***" : "<unset>")
        + ", baseUrl=" + baseUrl
        + ", model=" + model
        + ", connectTimeout=" + connectTimeout
        + ", timeout=" + timeout
        + ", maxRetries=" + maxRetries
        + "]";
  }
}