package com.lexi.words.ai;

import com.lexi.ai.error.AiErrorCategory;
import com.lexi.ai.error.AiMalformedResponseException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import com.lexi.grammar.ai.GrammarAiService;
import com.lexi.grammar.ai.GrammarPreviewResult;
import com.lexi.smartinput.dto.ClassifyInputResult;
import com.lexi.smartinput.service.SmartInputAiService;
import com.lexi.users.domain.CefrLevel;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VocabularyGrammarSmartInputAiServiceTest {

  private static ValidatorFactory validatorFactory;
  private static AiSchemaValidator schemaValidator;

  @BeforeAll
  static void setUp() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
    schemaValidator = new AiSchemaValidator(validatorFactory.getValidator());
  }

  @AfterAll
  static void tearDown() {
    validatorFactory.close();
  }

  @Test
  void shouldRejectInvalidMeaningVerdictInVerifyVocab() {
    AiGateway gateway = req -> new AiResponse("""
        {
          "isValid": true,
          "correctedTerm": "solicit",
          "meaningVerdict": "invalid_enum",
          "partOfSpeech": "verb",
          "phonetic": "/səˈlɪsɪt/",
          "meaning": "kêu gọi",
          "meaningEn": "ask for",
          "examples": [],
          "synonyms": [],
          "antonyms": [],
          "contextNote": ""
        }
        """);
    VocabularyAiService service = new VocabularyAiService(gateway, schemaValidator);

    assertThatThrownBy(() -> service.verifyVocab("solicit", "kêu gọi", CefrLevel.B1))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> assertThat(((AiMalformedResponseException) ex).getCategory())
            .isEqualTo(AiErrorCategory.SCHEMA_VIOLATION));
  }

  @Test
  void shouldNormalizeGrammarPreviewPayload() {
    AiGateway gateway = req -> new AiResponse("""
        {
          "isValid": true,
          "title": "Present Perfect",
          "formula": "S + have/has + V3",
          "explanation": "Diễn tả hành động bắt đầu trong quá khứ kéo dài đến hiện tại",
          "examples": ["I have lived here for 5 years — Tôi đã sống ở đây 5 năm"]
        }
        """);
    GrammarAiService service = new GrammarAiService(gateway, schemaValidator);

    GrammarPreviewResult result = service.normalizeGrammar("S + have/has + V3");

    assertThat(result.isValid()).isTrue();
    assertThat(result.title()).isEqualTo("Present Perfect");
    assertThat(result.examples()).hasSize(1);
  }

  @Test
  void shouldRejectInvalidTypeOrConfidenceInSmartInputClassify() {
    AiGateway badTypeGateway = req -> new AiResponse("""
        {
          "type": "flashcard",
          "confidence": 0.9,
          "term": "",
          "meaning": "",
          "rule": "",
          "reason": "test"
        }
        """);
    SmartInputAiService badTypeService = new SmartInputAiService(badTypeGateway, schemaValidator);

    assertThatThrownBy(() -> badTypeService.classify("test"))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> assertThat(((AiMalformedResponseException) ex).getCategory())
            .isEqualTo(AiErrorCategory.SCHEMA_VIOLATION));

    AiGateway badConfidenceGateway = req -> new AiResponse("""
        {
          "type": "vocabulary",
          "confidence": 1.5,
          "term": "design",
          "meaning": "thiết kế",
          "rule": "",
          "reason": "test"
        }
        """);
    SmartInputAiService badConfidenceService =
        new SmartInputAiService(badConfidenceGateway, schemaValidator);

    assertThatThrownBy(() -> badConfidenceService.classify("design: thiết kế"))
        .isInstanceOf(AiMalformedResponseException.class)
        .satisfies(ex -> assertThat(((AiMalformedResponseException) ex).getCategory())
            .isEqualTo(AiErrorCategory.SCHEMA_VIOLATION));

    AiGateway validGateway = req -> new AiResponse("""
        {
          "type": "vocabulary",
          "confidence": 0.95,
          "term": "design",
          "meaning": "thiết kế",
          "rule": "",
          "reason": "Định dạng từ: nghĩa"
        }
        """);
    SmartInputAiService validService = new SmartInputAiService(validGateway, schemaValidator);

    ClassifyInputResult result = validService.classify("design: thiết kế");
    assertThat(result.type()).isEqualTo("vocabulary");
    assertThat(result.confidence()).isEqualTo(0.95);
  }
}
