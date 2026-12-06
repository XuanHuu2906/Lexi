package com.lexi.conversation.ai;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import com.lexi.conversation.dto.TranscriptEntry;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ConversationAiService {

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public ConversationAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public String open(String scenario) {
    String systemPrompt =
        "You role-play a real-life English conversation to help a Vietnamese learner practise. "
            + "Scenario: " + scenario + ". Open the conversation naturally and in character with a short English line "
            + "(one or two sentences) that invites the learner to respond. Output only that line.";

    AiResponse response = aiGateway.generate(new AiRequest(
        "conversation_open",
        systemPrompt,
        "Please start the conversation.",
        AiOutputFormat.TEXT));

    return response.content().trim();
  }

  public ConversationTurnResult reply(
      String scenario,
      List<TranscriptEntry> history,
      String userMessage) {
    String systemPrompt =
        "You role-play a real-life English conversation to help a Vietnamese learner practise. "
            + "Scenario: " + scenario + ". Stay in character and keep the conversation going with \"reply\". "
            + "In \"feedback\", give short Vietnamese feedback on the learner's latest message. "
            + "In \"suggestion\", offer a more natural English phrasing of their message, or an empty string if already good. "
            + "Return a single valid JSON object with fields: reply, feedback, suggestion.";

    String transcriptText = history.stream()
        .map(m -> ("user".equals(m.role()) ? "Learner: " : "Partner: ") + m.content())
        .collect(Collectors.joining("\n"));

    String userPrompt = transcriptText.isEmpty()
        ? "Learner: " + userMessage
        : transcriptText + "\nLearner: " + userMessage;

    AiResponse response = aiGateway.generate(new AiRequest(
        "conversation_reply",
        systemPrompt,
        userPrompt,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), ConversationTurnResult.class);
  }

  public ConversationSummary summarize(
      String scenario,
      List<TranscriptEntry> transcript) {
    String systemPrompt =
        "You are an English coach summarising a completed role-play (scenario: " + scenario + "). "
            + "From the transcript, summarise the learner's strengths and weaknesses and give an overall encouraging assessment. "
            + "Write all three fields in Vietnamese. "
            + "Return a single valid JSON object with fields: strengths, weaknesses, overall.";

    String text = transcript.stream()
        .map(m -> ("user".equals(m.role()) ? "Learner: " : "Partner: ") + m.content())
        .collect(Collectors.joining("\n"));

    AiResponse response = aiGateway.generate(new AiRequest(
        "conversation_summary",
        systemPrompt,
        text.isBlank() ? "No turns recorded." : text,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), ConversationSummary.class);
  }
}
