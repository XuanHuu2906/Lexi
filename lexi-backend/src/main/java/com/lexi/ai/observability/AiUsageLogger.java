package com.lexi.ai.observability;

import com.lexi.ai.error.AiErrorCategory;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Logs AI provider call metadata and records Micrometer latency/error metrics
 * without ever logging API keys, authorization headers, or raw user prompts.
 */
@Component
public class AiUsageLogger {

  private static final Logger log = LoggerFactory.getLogger(AiUsageLogger.class);

  private final MeterRegistry meterRegistry;

  public AiUsageLogger() {
    this(null);
  }

  @Autowired
  public AiUsageLogger(@Autowired(required = false) MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  public void logSuccess(
      String feature,
      String provider,
      String model,
      long latencyMs) {
    String safeFeature = sanitizeToken(feature);
    String safeProvider = sanitizeToken(provider);
    String safeModel = sanitizeToken(model);

    log.info(
        "ai_call status=success feature={} provider={} model={} latencyMs={}",
        safeFeature,
        safeProvider,
        safeModel,
        latencyMs);

    if (meterRegistry != null) {
      meterRegistry.timer(
          "lexi.ai.call.latency",
          "feature", safeFeature,
          "provider", safeProvider,
          "status", "success")
          .record(latencyMs, TimeUnit.MILLISECONDS);
    }
  }

  public void logFailure(
      String feature,
      String provider,
      String model,
      long latencyMs,
      int providerStatus,
      AiErrorCategory category,
      boolean retryable) {
    String safeFeature = sanitizeToken(feature);
    String safeProvider = sanitizeToken(provider);
    String safeModel = sanitizeToken(model);
    String safeCategory = category != null ? category.name() : "UNKNOWN";

    log.warn(
        "ai_call status=failure feature={} provider={} model={} latencyMs={} httpStatus={} category={} retryable={}",
        safeFeature,
        safeProvider,
        safeModel,
        latencyMs,
        providerStatus,
        safeCategory,
        retryable);

    if (meterRegistry != null) {
      meterRegistry.counter(
          "lexi.ai.call.errors",
          "feature", safeFeature,
          "provider", safeProvider,
          "category", safeCategory,
          "retryable", String.valueOf(retryable))
          .increment();
    }
  }

  private String sanitizeToken(String value) {
    if (value == null || value.isBlank()) {
      return "unknown";
    }
    return value.replaceAll("[\\r\\n\\s]+", "_");
  }
}
