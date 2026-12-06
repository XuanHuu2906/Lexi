package com.lexi.skills.ai;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import com.lexi.skills.dto.ChatTurn;
import com.lexi.skills.dto.ContextAnalyzeResult;
import com.lexi.skills.dto.DictationFeedbackResult;
import com.lexi.skills.dto.DictationSentencesResult;
import com.lexi.skills.dto.PronunciationResult;
import com.lexi.skills.dto.TutorResult;
import com.lexi.skills.dto.WritingGradeResult;
import com.lexi.skills.pronunciation.AzureAssessment;
import com.lexi.skills.pronunciation.AzureWordScore;
import com.lexi.users.domain.CefrLevel;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class SkillsAiService {

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public SkillsAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public WritingGradeResult gradeWriting(String text) {
    String systemPrompt =
        "You are an English writing tutor for Vietnamese learners. Grade the submitted passage. "
            + "Return a single valid JSON object with fields: correctedText (string), "
            + "issues ([{original, correction, explanation (Vietnamese), type}]), "
            + "overallComment (Vietnamese), score (0..10).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "writing_grade",
        systemPrompt,
        text,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), WritingGradeResult.class);
  }

  public DictationSentencesResult generateDictation(
      CefrLevel level,
      Integer count,
      List<String> topics) {
    CefrLevel effectiveLevel = level != null ? level : CefrLevel.B1;
    int effectiveCount = count != null ? count : 8;
    String topicStr = (topics != null && !topics.isEmpty())
        ? String.join(", ", topics)
        : "daily life";

    String systemPrompt =
        "You write English sentences for a listen-and-type (dictation) exercise. "
            + "Produce exactly " + effectiveCount + " natural, self-contained sentences suitable for CEFR level "
            + effectiveLevel.name() + ", themed around: " + topicStr + ". "
            + "Return a single valid JSON object with field: sentences (array of non-blank strings).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "dictation_generate",
        systemPrompt,
        "Sinh " + effectiveCount + " câu tiếng Anh cấp độ " + effectiveLevel.name()
            + " về chủ đề: " + topicStr + ".",
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), DictationSentencesResult.class);
  }

  public DictationFeedbackResult explainDictation(String reference, String attempt) {
    String systemPrompt =
        "You help a Vietnamese learner doing an English dictation exercise. "
            + "Compare Attempt against Reference and write 1–3 short sentences in Vietnamese pointing out "
            + "specific words missed or wrong with a concrete tip. "
            + "Return a single valid JSON object with field: feedback (string).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "dictation_explain",
        systemPrompt,
        "Reference: " + reference + "\nAttempt: " + attempt,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), DictationFeedbackResult.class);
  }

  public String grammarQa(List<ChatTurn> history, String question) {
    String systemPrompt =
        "You are a friendly English grammar tutor for Vietnamese learners. "
            + "Answer grammar questions clearly in Vietnamese with a short English example. "
            + "Maintain the context of the ongoing conversation.";

    AiResponse response = aiGateway.generate(new AiRequest(
        "grammar_qa",
        systemPrompt,
        formatConversationPrompt(history, question),
        AiOutputFormat.TEXT));

    return response.content().trim();
  }

  public TutorResult askTutor(List<ChatTurn> history, String question) {
    String systemPrompt =
        "You are Lexi, a friendly and knowledgeable tutor for a Vietnamese English learner. "
            + "Explain clearly and concisely with concrete examples in the same language the learner writes in. "
            + "Return a single valid JSON object with fields: answer (markdown string), "
            + "words ([{term, meaning}]), grammar ([{title, rule}]).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "tutor_ask",
        systemPrompt,
        formatConversationPrompt(history, question),
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), TutorResult.class);
  }

  public ContextAnalyzeResult analyzeContext(String passage, CefrLevel level) {
    CefrLevel effectiveLevel = level != null ? level : CefrLevel.B1;
    String systemPrompt =
        "You help a Vietnamese learner (CEFR " + effectiveLevel.name() + ") read authentic text. "
            + "Identify words/phrases at or above level " + effectiveLevel.name() + ". "
            + "Return a single valid JSON object with fields: "
            + "highlights ([{word, meaning (Vietnamese), reason (Vietnamese)}]), note (Vietnamese).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "context_analyze",
        systemPrompt,
        passage,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), ContextAnalyzeResult.class);
  }

  public PronunciationResult scorePronunciationText(String referenceText, String recognizedText) {
    String systemPrompt =
        "You assess a Vietnamese learner's English pronunciation by comparing Heard against Target. "
            + "Return a single valid JSON object with fields: score (0..100), transcriptHeard (string), "
            + "mispronounced (array of strings), feedback (Vietnamese).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "pronunciation_score_text",
        systemPrompt,
        "Target: " + referenceText + "\nHeard: " + recognizedText,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), PronunciationResult.class);
  }

  public PronunciationResult scorePronunciationFromAzure(
      String referenceText,
      AzureAssessment assessment) {
    List<String> mispronounced = assessment.words().stream()
        .filter(w -> !"None".equalsIgnoreCase(w.errorType()) || w.accuracy() < 70.0)
        .map(AzureWordScore::word)
        .distinct()
        .toList();

    String feedback;
    try {
      String problems = assessment.words().stream()
          .filter(w -> !"None".equalsIgnoreCase(w.errorType()) || w.accuracy() < 70.0)
          .map(w -> w.word() + " (accuracy " + Math.round(w.accuracy()) + ", " + w.errorType() + ")")
          .collect(Collectors.joining("; "));
      if (problems.isEmpty()) {
        problems = "none";
      }

      String systemPrompt =
          "You are a warm, encouraging English pronunciation coach for a Vietnamese learner. "
              + "Write 1–3 short sentences of feedback in Vietnamese based strictly on the objective Azure scores. "
              + "Return a single valid JSON object with field: feedback (string).";

      String userPrompt = "Target sentence: " + referenceText
          + "\nRecognised: " + assessment.transcript()
          + "\nAccuracy: " + Math.round(assessment.accuracy())
          + ", Fluency: " + Math.round(assessment.fluency())
          + ", Completeness: " + Math.round(assessment.completeness())
          + ", Overall: " + Math.round(assessment.pronunciation())
          + "\nProblem words: " + problems;

      AiResponse response = aiGateway.generate(new AiRequest(
          "pronunciation_azure_feedback",
          systemPrompt,
          userPrompt,
          AiOutputFormat.JSON));

      feedback = schemaValidator.parseAndValidate(
          response.content(),
          DictationFeedbackResult.class).feedback();
    } catch (RuntimeException ex) {
      feedback = buildAzureFeedbackFallback(assessment, mispronounced);
    }

    double clampedScore = Math.max(0.0, Math.min(100.0, Math.round(assessment.pronunciation())));
    return new PronunciationResult(
        clampedScore,
        assessment.transcript(),
        mispronounced,
        feedback);
  }

  private String buildAzureFeedbackFallback(
      AzureAssessment assessment,
      List<String> mispronounced) {
    String base = "Điểm phát âm " + Math.round(assessment.pronunciation()) + "/100 "
        + "(độ chính xác " + Math.round(assessment.accuracy())
        + ", độ trôi chảy " + Math.round(assessment.fluency()) + "). ";
    if (!mispronounced.isEmpty()) {
      return base + "Cần luyện thêm: " + String.join(", ", mispronounced) + ".";
    }
    return base + "Phát âm rất tốt, tiếp tục phát huy!";
  }

  private String formatConversationPrompt(List<ChatTurn> history, String question) {
    if (history == null || history.isEmpty()) {
      return question;
    }
    String prior = history.stream()
        .map(t -> ("user".equals(t.role()) ? "Learner: " : "Tutor: ") + t.content())
        .collect(Collectors.joining("\n"));
    return prior + "\nLearner: " + question;
  }
}
