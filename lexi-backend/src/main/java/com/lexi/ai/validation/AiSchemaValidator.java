package com.lexi.ai.validation;

import com.lexi.ai.error.AiErrorCategory;
import com.lexi.ai.error.AiMalformedResponseException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Parses and validates JSON outputs returned by AI providers against both
 * Jakarta Bean Validation constraints and feature-specific domain invariants.
 */
@Component
public class AiSchemaValidator {

  private final JsonMapper aiJsonMapper;
  private final Validator validator;

  public AiSchemaValidator(Validator validator) {
    this.validator = Objects.requireNonNull(validator, "validator must not be null");
    this.aiJsonMapper = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .build();
  }

  public <T> T parseAndValidate(String rawJson, Class<T> targetType) {
    return parseAndValidate(rawJson, targetType, null);
  }

  public <T> T parseAndValidate(
      String rawJson,
      Class<T> targetType,
      Consumer<T> invariantValidator) {
    Objects.requireNonNull(targetType, "targetType must not be null");

    if (rawJson == null || rawJson.isBlank()) {
      throw new AiMalformedResponseException(
          "AI response JSON is blank",
          AiErrorCategory.EMPTY_RESPONSE,
          null);
    }

    T parsed;
    try {
      parsed = aiJsonMapper.readValue(rawJson, targetType);
    } catch (JacksonException e) {
      throw new AiMalformedResponseException(
          "AI response is not valid JSON for " + targetType.getSimpleName(),
          AiErrorCategory.MALFORMED_RESPONSE,
          e);
    }

    if (parsed == null) {
      throw new AiMalformedResponseException(
          "AI response parsed to null for " + targetType.getSimpleName(),
          AiErrorCategory.EMPTY_RESPONSE,
          null);
    }

    Set<ConstraintViolation<T>> violations = validator.validate(parsed);
    if (!violations.isEmpty()) {
      String details = violations.stream()
          .map(v -> v.getPropertyPath() + ": " + v.getMessage())
          .sorted()
          .collect(Collectors.joining("; "));
      throw new AiMalformedResponseException(
          "AI response schema validation failed: " + details,
          AiErrorCategory.SCHEMA_VIOLATION,
          null);
    }

    if (invariantValidator != null) {
      try {
        invariantValidator.accept(parsed);
      } catch (AiMalformedResponseException e) {
        throw e;
      } catch (IllegalArgumentException | IllegalStateException e) {
        throw new AiMalformedResponseException(
            "AI response invariant validation failed: " + e.getMessage(),
            AiErrorCategory.SCHEMA_VIOLATION,
            e);
      }
    }

    return parsed;
  }
}
