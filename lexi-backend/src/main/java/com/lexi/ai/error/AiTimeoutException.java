package com.lexi.ai.error;

public class AiTimeoutException extends AiProviderException {
  public AiTimeoutException(String message, Throwable cause) {
    super(message, 504, AiErrorCategory.TIMEOUT, true, cause);
  }
}
