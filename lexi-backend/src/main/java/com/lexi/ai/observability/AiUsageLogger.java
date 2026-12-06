package com.lexi.ai.observability;

import com.lexi.ai.error.AiErrorCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Logs AI provider call metadata without ever logging API keys, authorization headers,
 * or raw user prompts/responses.
 */
@Component
public class AiUsageLogger {

  private static final Logger log = LoggerFactory.getLogger(AiUsageLogger.class);

  public void logSuccess(
      String feature,
      String provider,
      String model,
      long latencyMs) {
    log.info(
        "ai_call status=success feature={} provider={} model={} latencyMs={}",
        sanitizeToken(feature),
        sanitizeToken(provider),
        sanitizeToken(model),
        latencyMs);
  }

  public void logFailure(
      String feature,
      String provider,
      String model,
      long latencyMs,
      int providerStatus,
      AiErrorCategory category,
      boolean retryable) {
    log.warn(
        "ai_call status=failure feature={} provider={} model={} latencyMs={} httpStatus={} category={} retryable={}",
        sanitizeToken(feature),
        sanitizeToken(provider),
        sanitizeToken(model),
        latencyMs,
        providerStatus,
        category,
        retryable);
  }

  private String sanitizeToken(String value) {
    if (value == null || value.isBlank()) {
      return "unknown";
    }
    return value.replaceAll("[\\r\\n\\s]+", "_");
  }
}
