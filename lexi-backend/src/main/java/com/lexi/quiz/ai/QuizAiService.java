package com.lexi.quiz.ai;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class QuizAiService {

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public QuizAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public AiQuizResponse generateQuiz(List<QuizWordInput> words) {
    String wordList = words.stream()
        .map(w -> w.term() + " = " + w.meaning())
        .collect(Collectors.joining("\n"));

    String systemPrompt =
        "You create a multiple-choice vocabulary quiz for a Vietnamese learner. "
            + "For each provided word, write one question with exactly 4 options and a single correct answer "
            + "(set \"answerIndex\" to the 0-based index of the correct option). "
            + "Vary the question style (meaning, usage in a sentence, synonym). "
            + "Add a short Vietnamese explanation. Return one question per word. "
            + "Return a single valid JSON object with field: questions "
            + "([{term, question, options (4 strings), answerIndex (0..3), explanation}]).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "quiz_generate",
        systemPrompt,
        "Danh sách từ:\n" + wordList,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(
        response.content(),
        AiQuizResponse.class,
        quiz -> {
          for (int i = 0; i < quiz.questions().size(); i++) {
            AiQuizQuestion q = quiz.questions().get(i);
            if (q.answerIndex() < 0 || q.answerIndex() >= q.options().size()) {
              throw new IllegalArgumentException(
                  "Question " + i + " answerIndex out of bounds");
            }
          }
        });
  }
}
