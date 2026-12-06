package com.lexi.ai.error;

public class AiMalformedResponseException extends AiProviderException {
  public AiMalformedResponseException(String message) {
    super(message, 502, AiErrorCategory.MALFORMED_RESPONSE, false);
  }

  public AiMalformedResponseException(String message, Throwable cause) {
    super(message, 502, AiErrorCategory.MALFORMED_RESPONSE, false, cause);
  }

  public AiMalformedResponseException(
      String message,
      AiErrorCategory category,
      Throwable cause) {
    super(message, 502, category, false, cause);
  }
}
