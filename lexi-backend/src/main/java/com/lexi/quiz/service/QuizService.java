package com.lexi.quiz.service;

import com.lexi.ai.workflow.TwoPhaseAiWorkflow;
import com.lexi.common.error.BadRequestException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.quiz.ai.AiQuizResponse;
import com.lexi.quiz.ai.QuizAiService;
import com.lexi.quiz.ai.QuizWordInput;
import com.lexi.quiz.domain.QuizResult;
import com.lexi.quiz.domain.QuizStatus;
import com.lexi.quiz.dto.GenerateQuizRequest;
import com.lexi.quiz.dto.GenerateQuizResponse;
import com.lexi.quiz.dto.LatestQuizResponse;
import com.lexi.quiz.dto.QuizClientQuestion;
import com.lexi.quiz.dto.QuizDetailQuestion;
import com.lexi.quiz.dto.QuizDetailResponse;
import com.lexi.quiz.dto.QuizQuestionResult;
import com.lexi.quiz.dto.SaveQuizProgressRequest;
import com.lexi.quiz.dto.SaveQuizProgressResponse;
import com.lexi.quiz.dto.SubmitQuizRequest;
import com.lexi.quiz.dto.SubmitQuizResponse;
import com.lexi.quiz.repository.QuizResultRepository;
import com.lexi.review.domain.SrsData;
import com.lexi.review.repository.SrsDataRepository;
import com.lexi.users.domain.User;
import com.lexi.users.repository.UserRepository;
import com.lexi.words.domain.Word;
import com.lexi.words.repository.WordRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class QuizService {

  private static final int MIN_WORDS_FOR_QUIZ = 4;
  private static final int DEFAULT_QUIZ_COUNT = 10;

  private final WordRepository wordRepository;
  private final SrsDataRepository srsDataRepository;
  private final QuizResultRepository quizResultRepository;
  private final UserRepository userRepository;
  private final QuizAiService quizAiService;
  private final TwoPhaseAiWorkflow twoPhaseAiWorkflow;
  private final JsonMapper jsonMapper;
  private final Clock clock;

  public QuizService(
      WordRepository wordRepository,
      SrsDataRepository srsDataRepository,
      QuizResultRepository quizResultRepository,
      UserRepository userRepository,
      QuizAiService quizAiService,
      TwoPhaseAiWorkflow twoPhaseAiWorkflow,
      JsonMapper jsonMapper,
      Clock clock) {
    this.wordRepository = wordRepository;
    this.srsDataRepository = srsDataRepository;
    this.quizResultRepository = quizResultRepository;
    this.userRepository = userRepository;
    this.quizAiService = quizAiService;
    this.twoPhaseAiWorkflow = twoPhaseAiWorkflow;
    this.jsonMapper = jsonMapper;
    this.clock = clock;
  }

  /**
   * UC11 — generate an MCQ quiz from saved words.
   * Uses TwoPhaseAiWorkflow so AI failures NEVER corrupt {@code quizzedInCycle}
   * and no DB transaction is held open during the AI HTTP call.
   */
  public GenerateQuizResponse generate(String userId, GenerateQuizRequest request) {
    int count = (request != null && request.count() != null)
        ? request.count()
        : DEFAULT_QUIZ_COUNT;

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          List<Word> words = wordRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(userId);
          if (words.size() < MIN_WORDS_FOR_QUIZ) {
            throw new BadRequestException(
                "Add at least 4 words to your notebook to generate a quiz");
          }

          List<String> wordIds = words.stream().map(Word::getId).toList();
          Map<String, SrsData> srsByWordId = srsDataRepository.findByWord_IdIn(wordIds)
              .stream()
              .collect(Collectors.toMap(
                  s -> s.getWord().getId(),
                  Function.identity()));

          List<QuizWordSelector.PoolWord> pool = words.stream()
              .map(w -> {
                SrsData srs = srsByWordId.get(w.getId());
                return new QuizWordSelector.PoolWord(
                    w.getId(),
                    w.getTerm(),
                    w.getMeaning(),
                    w.isQuizzedInCycle(),
                    srs != null ? srs.getNextReviewAt() : null,
                    srs != null ? srs.getEaseFactor() : null);
              })
              .toList();

          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          Random random = ThreadLocalRandom.current();
          return QuizWordSelector.select(pool, count, now, random);
        },
        plan -> {
          List<QuizWordInput> inputs = plan.selected().stream()
              .map(w -> new QuizWordInput(w.term(), w.meaning()))
              .toList();
          return quizAiService.generateQuiz(inputs);
        },
        (plan, aiQuiz) -> finalizeGeneratedQuiz(userId, plan, aiQuiz));
  }

  private GenerateQuizResponse finalizeGeneratedQuiz(
      String userId,
      QuizWordSelector.SelectionPlan plan,
      AiQuizResponse aiQuiz) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));

    if (plan.cycleReset()) {
      wordRepository.resetQuizzedInCycleByUserId(userId);
    }

    List<String> selectedIds = plan.selected().stream()
        .map(QuizWordSelector.PoolWord::id)
        .toList();
    if (!selectedIds.isEmpty()) {
      wordRepository.markQuizzedInCycleByIds(selectedIds);
    }

    List<StoredQuizQuestion> storedQuestions = aiQuiz.questions().stream()
        .map(q -> new StoredQuizQuestion(
            q.term(),
            q.question(),
            q.options(),
            q.answerIndex(),
            q.explanation(),
            null))
        .toList();

    JsonNode questionsJson = jsonMapper.valueToTree(storedQuestions);
    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    QuizResult quiz = new QuizResult(
        CUID.randomCUID1().toString(),
        user,
        storedQuestions.size(),
        questionsJson,
        now);

    QuizResult saved = quizResultRepository.save(quiz);

    List<QuizClientQuestion> clientQuestions = new ArrayList<>(storedQuestions.size());
    for (int i = 0; i < storedQuestions.size(); i++) {
      StoredQuizQuestion q = storedQuestions.get(i);
      clientQuestions.add(new QuizClientQuestion(i, q.term(), q.question(), q.options()));
    }

    return new GenerateQuizResponse(saved.getId(), saved.getTotal(), clientQuestions);
  }

  @Transactional(readOnly = true)
  public LatestQuizResponse latest(String userId) {
    QuizDetailResponse detail = quizResultRepository
        .findFirstByUser_IdOrderByCreatedAtDescIdDesc(userId)
        .map(this::toDetailResponse)
        .orElse(null);
    return new LatestQuizResponse(detail);
  }

  @Transactional(readOnly = true)
  public QuizDetailResponse get(String userId, String quizId) {
    QuizResult quiz = quizResultRepository.findByIdAndUser_Id(quizId, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
    return toDetailResponse(quiz);
  }

  @Transactional
  public SaveQuizProgressResponse saveProgress(
      String userId,
      String quizId,
      SaveQuizProgressRequest request) {
    QuizResult quiz = quizResultRepository.findByIdAndUser_IdForUpdate(quizId, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

    if (quiz.getStatus() == QuizStatus.COMPLETED) {
      throw new BadRequestException("Quiz already submitted");
    }

    List<StoredQuizQuestion> questions = readStoredQuestions(quiz.getQuestions());
    List<Integer> answers = request.answers();

    List<StoredQuizQuestion> updated = new ArrayList<>(questions.size());
    for (int i = 0; i < questions.size(); i++) {
      StoredQuizQuestion q = questions.get(i);
      Integer given = (i < answers.size()) ? answers.get(i) : null;
      if (given != null) {
        validateAnswerIndex(given, q.options().size());
        updated.add(q.withUserAnswer(given));
      } else {
        updated.add(q);
      }
    }

    quiz.updateProgress(jsonMapper.valueToTree(updated));
    return new SaveQuizProgressResponse(true);
  }

  @Transactional
  public SubmitQuizResponse submit(String userId, SubmitQuizRequest request) {
    QuizResult quiz = quizResultRepository
        .findByIdAndUser_IdForUpdate(request.quizId(), userId)
        .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

    if (quiz.getStatus() == QuizStatus.COMPLETED) {
      throw new BadRequestException("Quiz already submitted");
    }

    List<StoredQuizQuestion> questions = readStoredQuestions(quiz.getQuestions());
    List<Integer> answers = request.answers();

    int score = 0;
    List<StoredQuizQuestion> updated = new ArrayList<>(questions.size());
    List<QuizQuestionResult> results = new ArrayList<>(questions.size());

    for (int i = 0; i < questions.size(); i++) {
      StoredQuizQuestion q = questions.get(i);
      Integer rawGiven = (i < answers.size()) ? answers.get(i) : null;
      int given = (rawGiven != null) ? rawGiven : -1;
      validateAnswerIndex(given, q.options().size());

      boolean correct = given == q.answerIndex();
      if (correct) {
        score++;
      }
      updated.add(q.withUserAnswer(given));
      results.add(new QuizQuestionResult(
          i,
          correct,
          given,
          q.answerIndex(),
          q.explanation()));
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    quiz.complete(score, jsonMapper.valueToTree(updated), now);

    return new SubmitQuizResponse(quiz.getId(), score, quiz.getTotal(), results);
  }

  private void validateAnswerIndex(int answer, int optionCount) {
    if (answer < -1 || answer >= optionCount) {
      throw new BadRequestException(
          "Answer index must be -1 or between 0 and " + (optionCount - 1));
    }
  }

  private QuizDetailResponse toDetailResponse(QuizResult quiz) {
    List<StoredQuizQuestion> questions = readStoredQuestions(quiz.getQuestions());
    boolean completed = quiz.getStatus() == QuizStatus.COMPLETED;

    List<QuizDetailQuestion> detailQuestions = new ArrayList<>(questions.size());
    for (int i = 0; i < questions.size(); i++) {
      StoredQuizQuestion q = questions.get(i);
      detailQuestions.add(new QuizDetailQuestion(
          i,
          q.term(),
          q.question(),
          q.options(),
          q.userAnswer(),
          completed ? q.answerIndex() : null,
          completed ? q.explanation() : null));
    }

    return new QuizDetailResponse(
        quiz.getId(),
        quiz.getTotal(),
        quiz.getScore(),
        quiz.getStatus(),
        detailQuestions);
  }

  private List<StoredQuizQuestion> readStoredQuestions(JsonNode node) {
    if (node == null || !node.isArray()) {
      return List.of();
    }
    List<StoredQuizQuestion> list = new ArrayList<>(node.size());
    for (JsonNode item : node) {
      list.add(jsonMapper.treeToValue(item, StoredQuizQuestion.class));
    }
    return list;
  }
}
