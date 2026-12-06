package com.lexi.ai.validation;

import com.lexi.ai.error.AiErrorCategory;
import com.lexi.ai.error.AiMalformedResponseException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiSchemaValidatorTest {

  private static ValidatorFactory validatorFactory;
  private static AiSchemaValidator schemaValidator;

  enum Difficulty { EASY, MEDIUM, HARD }

  record SampleQuizQuestion(
      @NotBlank String prompt,
      @NotNull Difficulty difficulty,
      @NotNull @Size(min = 4, max = 4) List<@NotBlank String> options,
      @Min(0) @Max(3) int correctIndex,
      @Min(0) @Max(100) int score
  ) {}

  @BeforeAll
  static void setUp() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
    Validator validator = validatorFactory.getValidator();
    schemaValidator = new AiSchemaValidator(validator);
  }

  @AfterAll
  static void tearDown() {
    validatorFactory.close();
  }

  @Test
  void shouldParseAndValidateValidPayloadAndIgnoreExtraFields() {
    String json = """
        {
          "prompt": "Choose the synonym of 'happy'",
          "difficulty": "EASY",
          "options": ["glad", "sad", "angry", "tired"],
          "correctIndex": 0,
          "score": 85,
          "extraModelComment": "ignored safely"
        }
        """;

    SampleQuizQuestion result = schemaValidator.parseAndValidate(
        json,
        SampleQuizQuestion.class,
        q -> {
          if (q.correctIndex() >= q.options().size()) {
            throw new IllegalArgumentException("correctIndex out of bounds");
          }
        });

    assertThat(result.prompt()).isEqualTo("Choose the synonym of 'happy'");
    assertThat(result.difficulty()).isEqualTo(Difficulty.EASY);
    assertThat(result.options()).hasSize(4);
    assertThat(result.correctIndex()).isZero();
    assertThat(result.score()).isEqualTo(85);
  }

  @Test
  void shouldRejectSyntacticallyInvalidJson() {
    assertThatThrownBy(() -> schemaValidator.parseAndValidate(
        "{broken json",
        SampleQuizQuestion.class))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiMalformedResponseException aiEx = (AiMalformedResponseException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.MALFORMED_RESPONSE);
        });
  }

  @Test
  void shouldRejectBlankJson() {
    assertThatThrownBy(() -> schemaValidator.parseAndValidate(
        "   ",
        SampleQuizQuestion.class))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiMalformedResponseException aiEx = (AiMalformedResponseException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.EMPTY_RESPONSE);
        });
  }

  @Test
  void shouldRejectSchemaViolationsOnValidJson() {
    String json = """
        {
          "prompt": "",
          "difficulty": "EASY",
          "options": ["only", "two"],
          "correctIndex": 5,
          "score": 150
        }
        """;

    assertThatThrownBy(() -> schemaValidator.parseAndValidate(
        json,
        SampleQuizQuestion.class))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiMalformedResponseException aiEx = (AiMalformedResponseException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.SCHEMA_VIOLATION);
          assertThat(aiEx.getMessage())
              .contains("prompt")
              .contains("options")
              .contains("correctIndex")
              .contains("score");
        });
  }

  @Test
  void shouldRejectInvalidEnumValue() {
    String json = """
        {
          "prompt": "Pick one",
          "difficulty": "EXTREME",
          "options": ["a", "b", "c", "d"],
          "correctIndex": 1,
          "score": 50
        }
        """;

    assertThatThrownBy(() -> schemaValidator.parseAndValidate(
        json,
        SampleQuizQuestion.class))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiMalformedResponseException aiEx = (AiMalformedResponseException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.MALFORMED_RESPONSE);
        });
  }

  @Test
  void shouldRejectCustomInvariantViolation() {
    String json = """
        {
          "prompt": "Pick one",
          "difficulty": "MEDIUM",
          "options": ["dup", "dup", "c", "d"],
          "correctIndex": 0,
          "score": 50
        }
        """;

    assertThatThrownBy(() -> schemaValidator.parseAndValidate(
        json,
        SampleQuizQuestion.class,
        q -> {
          if (q.options().stream().distinct().count() != q.options().size()) {
            throw new IllegalArgumentException("options must be unique");
          }
        }))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> {
          AiMalformedResponseException aiEx = (AiMalformedResponseException) ex;
          assertThat(aiEx.getCategory()).isEqualTo(AiErrorCategory.SCHEMA_VIOLATION);
          assertThat(aiEx.getMessage()).contains("options must be unique");
        });
  }
}
