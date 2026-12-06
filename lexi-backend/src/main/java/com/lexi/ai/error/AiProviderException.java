package com.lexi.ai.error;

public class AiProviderException extends RuntimeException {
  private final int statusCode;
  private final AiErrorCategory category;
  private final boolean retryable;

  public AiProviderException(String message, int statusCode) {
    this(message, statusCode, AiErrorCategory.SERVER_ERROR, statusCode >= 500, null);
  }

  public AiProviderException(
      String message,
      int statusCode,
      AiErrorCategory category,
      boolean retryable) {
    this(message, statusCode, category, retryable, null);
  }

  public AiProviderException(
      String message,
      int statusCode,
      AiErrorCategory category,
      boolean retryable,
      Throwable cause) {
    super(message, cause);
    this.statusCode = statusCode;
    this.category = category;
    this.retryable = retryable;
  }

  public int getStatusCode() {
    return statusCode;
  }

  public AiErrorCategory getCategory() {
    return category;
  }

  public boolean isRetryable() {
    return retryable;
  }
}
