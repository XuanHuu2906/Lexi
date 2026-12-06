package com.lexi.ai.error;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import org.springframework.stereotype.Component;

@Component
public class AiErrorMapper {

  public AiProviderException mapMissingConfiguration() {
    return new AiConfigurationException(
        "AI service is not configured (missing AI_API_KEY)");
  }

  public AiProviderException mapHttpStatus(int statusCode) {
    if (statusCode == 429) {
      return new AiRateLimitException(
          "AI provider rate limit reached. Please try again later.");
    }
    if (statusCode == 401 || statusCode == 403) {
      return new AiProviderException(
          "AI provider authentication failed",
          502,
          AiErrorCategory.CLIENT_ERROR,
          false);
    }
    if (statusCode >= 400 && statusCode < 500) {
      return new AiProviderException(
          "AI provider rejected the request (status " + statusCode + ")",
          502,
          AiErrorCategory.CLIENT_ERROR,
          false);
    }
    return new AiProviderException(
        "AI provider is temporarily unavailable (status " + statusCode + ")",
        502,
        AiErrorCategory.SERVER_ERROR,
        true);
  }

  public AiProviderException mapContentFiltered() {
    return new AiProviderException(
        "The AI declined to answer this request",
        503,
        AiErrorCategory.CONTENT_FILTERED,
        false);
  }

  public AiMalformedResponseException mapEmptyResponse() {
    return new AiMalformedResponseException(
        "Empty response received from AI provider",
        AiErrorCategory.EMPTY_RESPONSE,
        null);
  }

  public AiMalformedResponseException mapMalformedResponse(String message, Throwable cause) {
    return new AiMalformedResponseException(
        message,
        AiErrorCategory.MALFORMED_RESPONSE,
        cause);
  }

  public AiProviderException mapTransportException(Throwable exception) {
    if (isTimeout(exception)) {
      return new AiTimeoutException("AI provider request timed out", exception);
    }
    return new AiProviderException(
        "Failed to communicate with AI provider",
        502,
        AiErrorCategory.NETWORK,
        true,
        exception);
  }

  private boolean isTimeout(Throwable throwable) {
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof SocketTimeoutException
          || current instanceof HttpTimeoutException) {
        return true;
      }
      String msg = current.getMessage();
      if (msg != null && msg.toLowerCase().contains("timed out")) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }
}
