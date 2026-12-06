package com.lexi.skills.pronunciation;

import com.lexi.common.error.ServiceUnavailableException;
import com.lexi.common.error.UnprocessableEntityException;
import com.lexi.config.AzureSpeechProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Azure Speech Pronunciation Assessment REST adapter.
 * Validates WAV format via {@link WavParser} before calling Azure and enforces
 * explicit connect/read timeouts.
 */
@Component
public class AzureSpeechRestAdapter implements PronunciationAssessor {

  private static final Logger log = LoggerFactory.getLogger(AzureSpeechRestAdapter.class);

  private final AzureSpeechProperties properties;
  private final JsonMapper jsonMapper;
  private final RestClient restClient;

  public AzureSpeechRestAdapter(
      AzureSpeechProperties properties,
      JsonMapper jsonMapper) {
    this.properties = properties;
    this.jsonMapper = jsonMapper;

    if (properties.isConfigured()) {
      SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
      factory.setConnectTimeout((int) properties.connectTimeout().toMillis());
      factory.setReadTimeout((int) properties.timeout().toMillis());

      this.restClient = RestClient.builder()
          .baseUrl(properties.resolvedBaseUrl())
          .requestFactory(factory)
          .defaultHeader("Ocp-Apim-Subscription-Key", properties.key())
          .build();
    } else {
      this.restClient = null;
    }
  }

  @Override
  public boolean isConfigured() {
    return properties.isConfigured() && restClient != null;
  }

  @Override
  public AzureAssessment assess(byte[] wavBytes, String referenceText) {
    if (!isConfigured()) {
      throw new ServiceUnavailableException(
          "Azure pronunciation assessment is not configured");
    }

    // Strict WAV validation (16kHz mono 16-bit PCM, <= 5 MiB, <= 60s) -> 422
    WavParser.parse(wavBytes);

    Map<String, Object> paParams = Map.of(
        "ReferenceText", referenceText,
        "GradingSystem", "HundredMark",
        "Granularity", "Phoneme",
        "Dimension", "Comprehensive",
        "EnableMiscue", true);
    String paHeader = Base64.getEncoder().encodeToString(
        jsonMapper.writeValueAsString(paParams).getBytes(StandardCharsets.UTF_8));

    try {
      String rawBody = restClient.post()
          .uri("/speech/recognition/conversation/cognitiveservices/v1?language=en-US&format=detailed")
          .header("Content-Type", "audio/wav; codecs=\"audio/pcm\"; samplerate=16000")
          .header("Accept", "application/json")
          .header("Pronunciation-Assessment", paHeader)
          .body(wavBytes)
          .retrieve()
          .onStatus(HttpStatusCode::isError, (req, res) -> {
            log.warn("Azure Speech assessment failed with status={}", res.getStatusCode().value());
            throw new ServiceUnavailableException(
                "Pronunciation assessment failed, please try again");
          })
          .body(String.class);

      if (rawBody == null || rawBody.isBlank()) {
        throw new ServiceUnavailableException(
            "Pronunciation assessment failed, please try again");
      }

      return parseAzureResponse(rawBody);
    } catch (UnprocessableEntityException | ServiceUnavailableException e) {
      throw e;
    } catch (Exception e) {
      log.warn("Azure Speech assessment transport/parse failure: {}", e.getClass().getSimpleName());
      throw new ServiceUnavailableException(
          "Pronunciation assessment failed, please try again");
    }
  }

  private AzureAssessment parseAzureResponse(String rawBody) {
    JsonNode root = jsonMapper.readTree(rawBody);
    String recognitionStatus = root.path("RecognitionStatus").asString("");

    if ("NoMatch".equalsIgnoreCase(recognitionStatus)
        || "InitialSilenceTimeout".equalsIgnoreCase(recognitionStatus)) {
      throw new UnprocessableEntityException(
          "No clear speech detected, please try again");
    }
    if (!"Success".equalsIgnoreCase(recognitionStatus)) {
      throw new ServiceUnavailableException(
          "Pronunciation assessment failed, please try again");
    }

    JsonNode nBest = root.path("NBest");
    if (!nBest.isArray() || nBest.isEmpty()) {
      throw new UnprocessableEntityException(
          "No clear speech detected, please try again");
    }

    JsonNode best = nBest.get(0);
    String transcript = best.path("Display").asString(root.path("DisplayText").asString(""));

    JsonNode pa = best.has("PronunciationAssessment")
        ? best.path("PronunciationAssessment")
        : best;

    double accuracy = pa.path("AccuracyScore").asDouble(0.0);
    double fluency = pa.path("FluencyScore").asDouble(0.0);
    double completeness = pa.path("CompletenessScore").asDouble(0.0);
    double pronunciation = pa.path("PronScore").asDouble(accuracy);

    List<AzureWordScore> words = new ArrayList<>();
    JsonNode wordsNode = best.path("Words");
    if (wordsNode.isArray()) {
      for (JsonNode w : wordsNode) {
        JsonNode wPa = w.has("PronunciationAssessment")
            ? w.path("PronunciationAssessment")
            : w;
        words.add(new AzureWordScore(
            w.path("Word").asString(""),
            wPa.path("AccuracyScore").asDouble(0.0),
            wPa.path("ErrorType").asString("None")));
      }
    }

    return new AzureAssessment(
        accuracy,
        fluency,
        completeness,
        pronunciation,
        transcript,
        words);
  }
}
