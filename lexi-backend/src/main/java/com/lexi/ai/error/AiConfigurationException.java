package com.lexi.ai.error;

public class AiConfigurationException extends AiProviderException {
  public AiConfigurationException(String message) {
    super(message, 503, AiErrorCategory.CONFIGURATION, false);
  }
}
