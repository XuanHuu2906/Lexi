package com.lexi.ai.error;

public class AiRateLimitException extends AiProviderException {
  public AiRateLimitException(String message) {
    super(message, 429, AiErrorCategory.RATE_LIMIT, true);
  }
}
