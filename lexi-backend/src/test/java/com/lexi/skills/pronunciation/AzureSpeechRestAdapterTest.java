package com.lexi.skills.pronunciation;

import com.lexi.common.error.ServiceUnavailableException;
import com.lexi.common.error.UnprocessableEntityException;
import com.lexi.config.AzureSpeechProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AzureSpeechRestAdapterTest {

  private HttpServer server;
  private String baseUrl;
  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  @Test
  void shouldRejectWhenUnconfigured() {
    AzureSpeechProperties props = new AzureSpeechProperties("", "", baseUrl, Duration.ofSeconds(2), Duration.ofSeconds(2));
    AzureSpeechRestAdapter adapter = new AzureSpeechRestAdapter(props, jsonMapper);

    assertThat(adapter.isConfigured()).isFalse();
    assertThatThrownBy(() -> adapter.assess(new byte[10], "hello"))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void shouldParseSuccessfulAzureAssessment() {
    server.createContext("/speech/recognition/conversation/cognitiveservices/v1", exchange -> {
      assertThat(exchange.getRequestHeaders().getFirst("Ocp-Apim-Subscription-Key"))
          .isEqualTo("azure-key");
      assertThat(exchange.getRequestHeaders().getFirst("Pronunciation-Assessment"))
          .isNotBlank();
      writeJson(exchange, 200, """
          {
            "RecognitionStatus": "Success",
            "NBest": [
              {
                "Display": "Hello world",
                "PronunciationAssessment": {
                  "AccuracyScore": 92.0,
                  "FluencyScore": 88.0,
                  "CompletenessScore": 100.0,
                  "PronScore": 91.0
                },
                "Words": [
                  {"Word": "Hello", "PronunciationAssessment": {"AccuracyScore": 95.0, "ErrorType": "None"}},
                  {"Word": "world", "PronunciationAssessment": {"AccuracyScore": 65.0, "ErrorType": "Mispronunciation"}}
                ]
              }
            ]
          }
          """);
    });

    AzureSpeechProperties props = new AzureSpeechProperties(
        "azure-key", "eastus", baseUrl, Duration.ofSeconds(2), Duration.ofSeconds(2));
    AzureSpeechRestAdapter adapter = new AzureSpeechRestAdapter(props, jsonMapper);
    byte[] wav = WavParserTest.buildPcmWav(16_000, 1, 16, 16_000);

    AzureAssessment result = adapter.assess(wav, "Hello world");

    assertThat(result.pronunciation()).isEqualTo(91.0);
    assertThat(result.transcript()).isEqualTo("Hello world");
    assertThat(result.words()).hasSize(2);
    assertThat(result.words().get(1).errorType()).isEqualTo("Mispronunciation");
  }

  @Test
  void shouldMapNoMatchTo422AndTimeoutTo503() {
    server.createContext("/speech/recognition/conversation/cognitiveservices/v1", exchange ->
        writeJson(exchange, 200, """
            {"RecognitionStatus": "NoMatch"}
            """));

    AzureSpeechProperties props = new AzureSpeechProperties(
        "azure-key", "eastus", baseUrl, Duration.ofSeconds(2), Duration.ofMillis(200));
    AzureSpeechRestAdapter adapter = new AzureSpeechRestAdapter(props, jsonMapper);
    byte[] wav = WavParserTest.buildPcmWav(16_000, 1, 16, 16_000);

    assertThatThrownBy(() -> adapter.assess(wav, "Hello"))
        .isInstanceOf(UnprocessableEntityException.class);
  }

  @Test
  void shouldMapAzureTimeoutTo503() throws IOException {
    server.createContext("/speech/recognition/conversation/cognitiveservices/v1", exchange -> {
      try {
        Thread.sleep(400);
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
      writeJson(exchange, 200, """
          {"RecognitionStatus": "Success"}
          """);
    });

    AzureSpeechProperties props = new AzureSpeechProperties(
        "azure-key", "eastus", baseUrl, Duration.ofSeconds(1), Duration.ofMillis(100));
    AzureSpeechRestAdapter adapter = new AzureSpeechRestAdapter(props, jsonMapper);
    byte[] wav = WavParserTest.buildPcmWav(16_000, 1, 16, 16_000);

    assertThatThrownBy(() -> adapter.assess(wav, "Hello"))
        .isInstanceOf(ServiceUnavailableException.class);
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
