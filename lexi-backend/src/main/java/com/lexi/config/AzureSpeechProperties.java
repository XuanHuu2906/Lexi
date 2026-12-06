package com.lexi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "lexi.azure.speech")
public record AzureSpeechProperties(
    String key,
    String region,
    String baseUrl,
    Duration connectTimeout,
    Duration timeout
) {
  public AzureSpeechProperties {
    if (connectTimeout == null) {
      connectTimeout = Duration.ofSeconds(5);
    }
    if (timeout == null) {
      timeout = Duration.ofSeconds(15);
    }
  }

  public boolean isConfigured() {
    return key != null && !key.isBlank()
        && region != null && !region.isBlank();
  }

  public String resolvedBaseUrl() {
    if (baseUrl != null && !baseUrl.isBlank()) {
      return baseUrl;
    }
    return "https://" + region + ".stt.speech.microsoft.com";
  }

  @Override
  public String toString() {
    return "AzureSpeechProperties[key=" + (isConfigured() ? "***" : "<unset>")
        + ", region=" + region
        + ", connectTimeout=" + connectTimeout
        + ", timeout=" + timeout + "]";
  }
}
