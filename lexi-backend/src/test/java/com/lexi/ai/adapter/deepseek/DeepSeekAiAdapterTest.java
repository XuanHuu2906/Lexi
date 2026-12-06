package com.lexi.ai.adapter.deepseek;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.lexi.ai.error.AiConfigurationException;
import com.lexi.ai.error.AiErrorCategory;
import com.lexi.ai.error.AiErrorMapper;
import com.lexi.ai.error.AiMalformedResponseException;
import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.error.AiRateLimitException;
import com.lexi.ai.error.AiTimeoutException;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.observability.AiUsageLogger;
import com.lexi.config.AiProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeepSeekAiAdapterTest {

  private static final String SECRET_KEY = "sk-super-secret-test-key-999";

  private HttpServer server;
  private String baseUrl;
  private AiErrorMapper errorMapper;
  private AiUsageLogger usageLogger;
  private ListAppender<ILoggingEvent> logAppender;
  private Logger usageLog;

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    errorMapper = new AiErrorMapper();
    usageLogger = new AiUsageLogger();

    usageLog = (Logger) LoggerFactory.getLogger(AiUsageLogger.class);
    logAppender = new ListAppender<>();
    logAppender.start();
    usageLog.addAppender(logAppender);
  }

  @AfterEach
  void tearDown() {
    usageLog.detachAppender(logAppender);
    server.stop(0);
  }

  private DeepSeekAiAdapter adapterWith(String apiKey, Duration timeout) {
    AiProperties props = new AiProperties(
        "deepseek",
        apiKey,
        baseUrl,
        "deepseek-chat",
        Duration.ofSeconds(2),
        timeout,
        0);
    return new DeepSeekAiAdapter(props, errorMapper, usageLogger);
  }

  @Test
  void shouldRejectWhenApiKeyIsMissingWithoutCallingProvider() {
    AtomicInteger calls = new AtomicInteger();
    server.createContext("/chat/completions", exchange -> {
      calls.incrementAndGet();
      exchange.sendResponseHeaders(200, -1);
      exchange.close();
    });

    DeepSeekAiAdapter adapter = adapterWith("", Duration.ofSeconds(2));
    AiRequest request = new AiRequest("vocab_lookup", "sys", "hello", AiOutputFormat.JSON);

    assertThatThrownBy(() -> adapter.generate(request))
        .isInstanceOf(AiConfigurationException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(503);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.CONFIGURATION);
          assertThat(aiEx.isRetryable()).isFalse();
        });
    assertThat(calls.get()).isZero();
  }

  @Test
  void shouldReturnTextContentAndSendAuthorizationHeader() {
    AtomicReference<String> authHeader = new AtomicReference<>();
    AtomicReference<String> requestBody = new AtomicReference<>();
    server.createContext("/chat/completions", exchange -> {
      authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      writeJson(exchange, 200, """
          {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"  Hello learner!  "}}]}
          """);
    });

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));
    AiResponse response = adapter.generate(
        new AiRequest("tutor_ask", "Be helpful", "Explain tenses", AiOutputFormat.TEXT));

    assertThat(response.content()).isEqualTo("Hello learner!");
    assertThat(authHeader.get()).isEqualTo("Bearer " + SECRET_KEY);
    assertThat(requestBody.get()).doesNotContain("json_object");
    assertLogsNeverContainSecret();
  }

  @Test
  void shouldSendJsonResponseFormatForJsonRequests() {
    AtomicReference<String> requestBody = new AtomicReference<>();
    server.createContext("/chat/completions", exchange -> {
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      writeJson(exchange, 200, """
          {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"{\\"word\\":\\"lexi\\"}"}}]}
          """);
    });

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));
    AiResponse response = adapter.generate(
        new AiRequest("vocab_lookup", "Return JSON", "lexi", AiOutputFormat.JSON));

    assertThat(response.content()).isEqualTo("{\"word\":\"lexi\"}");
    assertThat(requestBody.get()).contains("\"type\":\"json_object\"");
    assertLogsNeverContainSecret();
  }

  @Test
  void shouldMap429ToRateLimitException() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 429, """
            {"error":{"message":"rate limit"}}
            """));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.JSON)))
        .isInstanceOf(AiRateLimitException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(429);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.RATE_LIMIT);
          assertThat(aiEx.isRetryable()).isTrue();
        });
    assertLogsNeverContainSecret();
  }

  @Test
  void shouldMap4xxToNonRetryableClientError() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 401, """
            {"error":{"message":"Invalid api key sk-super-secret-test-key-999"}}
            """));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.JSON)))
        .isInstanceOf(AiProviderException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(502);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.CLIENT_ERROR);
          assertThat(aiEx.isRetryable()).isFalse();
          assertThat(aiEx.getMessage()).doesNotContain(SECRET_KEY);
        });
    assertLogsNeverContainSecret();
  }

  @Test
  void shouldMap5xxToRetryableServerError() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 500, """
            {"error":{"message":"internal error"}}
            """));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.JSON)))
        .isInstanceOf(AiProviderException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(502);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.SERVER_ERROR);
          assertThat(aiEx.isRetryable()).isTrue();
        });
  }

  @Test
  void shouldMapReadTimeoutToAiTimeoutException() {
    server.createContext("/chat/completions", exchange -> {
      try {
        Thread.sleep(500);
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
      writeJson(exchange, 200, """
          {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"late"}}]}
          """);
    });

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofMillis(150));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.TEXT)))
        .isInstanceOf(AiTimeoutException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(504);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.TIMEOUT);
          assertThat(aiEx.isRetryable()).isTrue();
        });
  }

  @Test
  void shouldMapMalformedProviderJsonToMalformedResponseException() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 200, "{not valid json"));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.JSON)))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(502);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.MALFORMED_RESPONSE);
          assertThat(aiEx.isRetryable()).isFalse();
        });
  }

  @Test
  void shouldMapEmptyContentToMalformedResponseException() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 200, """
            {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"   "}}]}
            """));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("vocab_lookup", "sys", "user", AiOutputFormat.JSON)))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.EMPTY_RESPONSE);
        });
  }

  @Test
  void shouldMapContentFilterFinishReasonTo503() {
    server.createContext("/chat/completions", exchange ->
        writeJson(exchange, 200, """
            {"choices":[{"finish_reason":"content_filter","message":{"role":"assistant","content":""}}]}
            """));

    DeepSeekAiAdapter adapter = adapterWith(SECRET_KEY, Duration.ofSeconds(2));

    assertThatThrownBy(() -> adapter.generate(
        new AiRequest("tutor_ask", "sys", "user", AiOutputFormat.TEXT)))
        .isInstanceOf(AiProviderException.class)
        .satisfies(ex -> {
          AiProviderException aiEx = (AiProviderException) ex;
          assertThat(aiEx.getStatusCode()).isEqualTo(503);
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.CONTENT_FILTERED);
          assertThat(aiEx.isRetryable()).isFalse();
        });
  }

  private void assertLogsNeverContainSecret() {
    assertThat(logAppender.list).isNotEmpty();
    assertThat(logAppender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .allSatisfy(msg -> assertThat(msg).doesNotContain(SECRET_KEY));
  }

  private void writeJson(
      com.sun.net.httpserver.HttpExchange exchange,
      int status,
      String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream os = exchange.getResponseBody()) {
      os.write(bytes);
    }
  }
}
