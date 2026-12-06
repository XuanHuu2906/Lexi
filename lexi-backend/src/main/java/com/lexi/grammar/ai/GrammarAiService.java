package com.lexi.grammar.ai;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import org.springframework.stereotype.Service;

@Service
public class GrammarAiService {

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public GrammarAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public GrammarPreviewResult normalizeGrammar(String rule) {
    String systemPrompt =
        "You turn a Vietnamese learner's note into a clean, reusable English grammar rule. "
            + "Extract only the underlying grammar point and generalise it so it applies to any sentence. "
            + "Return a single valid JSON object with fields: isValid (boolean), title (string), "
            + "formula (string), explanation (string in Vietnamese), examples (array of \"English — Vietnamese\").";

    AiResponse response = aiGateway.generate(new AiRequest(
        "grammar_preview",
        systemPrompt,
        rule,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), GrammarPreviewResult.class);
  }

  public GrammarExamplesResult generateExamples(String formula, String explanation, int count) {
    int effectiveCount = count > 0 ? count : 3;
    String systemPrompt =
        "You generate example sentences that illustrate an English grammar rule for a Vietnamese learner. "
            + "Produce " + effectiveCount + " clear examples, each as \"English — Vietnamese\". "
            + "Return a single valid JSON object with field: examples (array of non-blank strings).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "grammar_examples",
        systemPrompt,
        "Công thức: " + formula + "\nGiải thích: " + explanation,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), GrammarExamplesResult.class);
  }
}
