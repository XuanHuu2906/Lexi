package com.lexi.smartinput.service;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import com.lexi.smartinput.dto.ClassifyInputResult;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class SmartInputAiService {

  private static final Set<String> VALID_TYPES = Set.of("vocabulary", "grammar", "unknown");

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public SmartInputAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public ClassifyInputResult classify(String input) {
    String systemPrompt =
        "You route a Vietnamese learner's free-text quick-input to the right store. "
            + "Decide whether the input is a vocabulary entry (e.g. \"design: thiết kế\"), "
            + "a grammar rule, or unknown. "
            + "Return a single valid JSON object with fields: type (\"vocabulary\"|\"grammar\"|\"unknown\"), "
            + "confidence (0..1), term, meaning, rule, reason (short Vietnamese explanation).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "smart_input_classify",
        systemPrompt,
        input,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(
        response.content(),
        ClassifyInputResult.class,
        result -> {
          if (!VALID_TYPES.contains(result.type())) {
            throw new IllegalArgumentException("type must be vocabulary, grammar, or unknown");
          }
        });
  }
}
