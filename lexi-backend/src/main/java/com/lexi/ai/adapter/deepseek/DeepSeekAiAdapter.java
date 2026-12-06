package com.lexi.ai.adapter.deepseek;

import com.lexi.ai.adapter.deepseek.dto.DeepSeekChatRequest;
import com.lexi.ai.adapter.deepseek.dto.DeepSeekChatResponse;
import com.lexi.ai.error.AiErrorMapper;
import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.observability.AiUsageLogger;
import com.lexi.config.AiProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Objects;

@Component
@ConditionalOnProperty(name = "lexi.ai.adapter", havingValue = "deepseek", matchIfMissing = false)
public class DeepSeekAiAdapter implements AiGateway {

  private static final String PROVIDER_NAME = "deepseek";

  private final RestClient restClient;
  private final AiProperties properties;
  private final AiErrorMapper errorMapper;
  private final AiUsageLogger usageLogger;

  @Autowired
  public DeepSeekAiAdapter(
      AiProperties properties,
      AiErrorMapper errorMapper,
      AiUsageLogger usageLogger) {
    this(properties, errorMapper, usageLogger, buildRestClient(properties));
  }

  DeepSeekAiAdapter(
      AiProperties properties,
      AiErrorMapper errorMapper,
      AiUsageLogger usageLogger,
      RestClient restClient) {
    this.properties = Objects.requireNonNull(properties, "properties must not be null");
    this.errorMapper = Objects.requireNonNull(errorMapper, "errorMapper must not be null");
    this.usageLogger = Objects.requireNonNull(usageLogger, "usageLogger must not be null");
    this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
  }

  private static RestClient buildRestClient(AiProperties properties) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout((int) properties.connectTimeout().toMillis());
    requestFactory.setReadTimeout((int) properties.timeout().toMillis());

    RestClient.Builder builder = RestClient.builder()
        .baseUrl(properties.baseUrl())
        .requestFactory(requestFactory)
        .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE);

    if (properties.isConfigured()) {
      builder.defaultHeader("Authorization", "Bearer " + properties.apiKey());
    }

    return builder.build();
  }

  @Override
  public AiResponse generate(AiRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    long startNanos = System.nanoTime();

    if (!properties.isConfigured()) {
      AiProviderException ex = errorMapper.mapMissingConfiguration();
      usageLogger.logFailure(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos),
          ex.getStatusCode(),
          ex.getCategory(),
          ex.isRetryable());
      throw ex;
    }

    DeepSeekChatRequest payload = request.outputFormat() == AiOutputFormat.JSON
        ? DeepSeekChatRequest.jsonRequest(
            properties.model(),
            request.systemPrompt(),
            request.userPrompt())
        : DeepSeekChatRequest.textRequest(
            properties.model(),
            request.systemPrompt(),
            request.userPrompt());

    try {
      DeepSeekChatResponse response = restClient.post()
          .uri("/chat/completions")
          .body(payload)
          .retrieve()
          .onStatus(HttpStatusCode::isError, (req, res) -> {
            int statusCode = res.getStatusCode().value();
            throw errorMapper.mapHttpStatus(statusCode);
          })
          .body(DeepSeekChatResponse.class);

      if (response == null) {
        throw errorMapper.mapEmptyResponse();
      }

      if (response.isContentFiltered()) {
        throw errorMapper.mapContentFiltered();
      }

      String content = response.extractContent();
      if (content.isBlank()) {
        throw errorMapper.mapEmptyResponse();
      }

      usageLogger.logSuccess(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos));

      return new AiResponse(content.trim());

    } catch (AiProviderException e) {
      usageLogger.logFailure(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos),
          e.getStatusCode(),
          e.getCategory(),
          e.isRetryable());
      throw e;
    } catch (HttpMessageNotReadableException e) {
      AiProviderException mapped = errorMapper.mapMalformedResponse(
          "Malformed JSON response from AI provider",
          e);
      usageLogger.logFailure(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos),
          mapped.getStatusCode(),
          mapped.getCategory(),
          mapped.isRetryable());
      throw mapped;
    } catch (RestClientException e) {
      AiProviderException mapped = isSerializationFailure(e)
          ? errorMapper.mapMalformedResponse("Malformed JSON response from AI provider", e)
          : errorMapper.mapTransportException(e);
      usageLogger.logFailure(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos),
          mapped.getStatusCode(),
          mapped.getCategory(),
          mapped.isRetryable());
      throw mapped;
    } catch (Exception e) {
      AiProviderException mapped = errorMapper.mapTransportException(e);
      usageLogger.logFailure(
          request.featureName(),
          PROVIDER_NAME,
          properties.model(),
          elapsedMs(startNanos),
          mapped.getStatusCode(),
          mapped.getCategory(),
          mapped.isRetryable());
      throw mapped;
    }
  }

  private boolean isSerializationFailure(Throwable throwable) {
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof HttpMessageNotReadableException) {
        return true;
      }
      String name = current.getClass().getName();
      if (name.contains("jackson") || name.contains("Json")) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private long elapsedMs(long startNanos) {
    return (System.nanoTime() - startNanos) / 1_000_000L;
  }
}
