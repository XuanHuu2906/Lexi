package com.lexi.quiz.controller;

import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.common.error.BadRequestException;
import com.lexi.config.PostgresTestConfig;
import com.lexi.quiz.dto.SubmitQuizRequest;
import com.lexi.quiz.service.QuizService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
@Sql(scripts = {
    "/sql/user-repository-schema.sql",
    "/sql/auth-refresh-tokens.sql",
    "/sql/quiz-result-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class QuizIntegrationTest {

  private static final String SAMPLE_AI_QUIZ_JSON = """
      {
        "questions": [
          {
            "term": "alpha",
            "question": "What does alpha mean?",
            "options": ["one", "two", "three", "four"],
            "answerIndex": 0,
            "explanation": "alpha nghĩa là một"
          },
          {
            "term": "beta",
            "question": "What does beta mean?",
            "options": ["one", "two", "three", "four"],
            "answerIndex": 1,
            "explanation": "beta nghĩa là hai"
          },
          {
            "term": "gamma",
            "question": "What does gamma mean?",
            "options": ["one", "two", "three", "four"],
            "answerIndex": 2,
            "explanation": "gamma nghĩa là ba"
          },
          {
            "term": "delta",
            "question": "What does delta mean?",
            "options": ["one", "two", "three", "four"],
            "answerIndex": 3,
            "explanation": "delta nghĩa là bốn"
          }
        ]
      }
      """;

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private QuizService quizService;

  @Autowired
  private JsonMapper jsonMapper;

  @MockitoBean
  private AiGateway aiGateway;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'quiz-%@lexi.test'");
  }

  @Test
  void shouldRejectGenerateWhenFewerThanFourWords() throws Exception {
    Session session = register("quiz-few@lexi.test");
    addWord(session, "alpha", "one");
    addWord(session, "beta", "two");
    addWord(session, "gamma", "three");

    mockMvc.perform(post("/quiz/generate")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"count": 4}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message")
            .value("Add at least 4 words to your notebook to generate a quiz"));

    verify(aiGateway, never()).generate(any());
  }

  @Test
  void shouldNotCorruptQuizCycleWhenAiFails() throws Exception {
    String email = "quiz-cycle-safe@lexi.test";
    Session session = register(email);
    addFourWords(session);

    when(aiGateway.generate(any(AiRequest.class)))
        .thenThrow(new AiProviderException("AI down", 502));

    mockMvc.perform(post("/quiz/generate")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"count": 4}
                """))
        .andExpect(status().isBadGateway());

    Integer quizzedCount = jdbcTemplate.queryForObject(
        """
            SELECT COUNT(*)
            FROM words w
            JOIN users u ON u.id = w."userId"
            WHERE u.email = ?
              AND w."quizzedInCycle" = true
            """,
        Integer.class,
        email);
    assertThat(quizzedCount).isZero();
  }

  @Test
  void shouldHideAnswersUntilSubmittedSaveProgressAndGrade() throws Exception {
    String email = "quiz-flow@lexi.test";
    Session session = register(email);
    addFourWords(session);

    when(aiGateway.generate(any(AiRequest.class)))
        .thenReturn(new AiResponse(SAMPLE_AI_QUIZ_JSON));

    MvcResult genResult = mockMvc.perform(post("/quiz/generate")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"count": 4}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.total").value(4))
        .andExpect(jsonPath("$.data.questions[0].answerIndex").doesNotExist())
        .andExpect(jsonPath("$.data.questions[0].explanation").doesNotExist())
        .andReturn();

    JsonNode genBody = jsonMapper.readTree(genResult.getResponse().getContentAsString());
    String quizId = genBody.path("data").path("quizId").asString();
    assertThat(quizId).isNotBlank();

    // Save partial progress
    mockMvc.perform(patch("/quiz/" + quizId + "/progress")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"answers": [0, null, 2]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.saved").value(true));

    // Reject out-of-range answer index
    mockMvc.perform(patch("/quiz/" + quizId + "/progress")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"answers": [5]}
                """))
        .andExpect(status().isBadRequest());

    // Resume via GET /quiz/{id} — answers still hidden!
    mockMvc.perform(get("/quiz/" + quizId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
        .andExpect(jsonPath("$.data.questions[0].userAnswer").value(0))
        .andExpect(jsonPath("$.data.questions[1].userAnswer").value((Object) null))
        .andExpect(jsonPath("$.data.questions[0].answerIndex").doesNotExist())
        .andExpect(jsonPath("$.data.questions[0].explanation").doesNotExist());

    // GET /quiz/latest returns the same quiz
    mockMvc.perform(get("/quiz/latest")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.quiz.quizId").value(quizId));

    // Submit quiz (3 right, 1 wrong)
    mockMvc.perform(post("/quiz/submit")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"quizId": "%s", "answers": [0, 1, 2, 0]}
                """.formatted(quizId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.score").value(3))
        .andExpect(jsonPath("$.data.total").value(4))
        .andExpect(jsonPath("$.data.results[0].correct").value(true))
        .andExpect(jsonPath("$.data.results[3].correct").value(false))
        .andExpect(jsonPath("$.data.results[3].answerIndex").value(3));

    // After COMPLETED, GET /quiz/{id} reveals answers & explanations
    mockMvc.perform(get("/quiz/" + quizId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("COMPLETED"))
        .andExpect(jsonPath("$.data.score").value(3))
        .andExpect(jsonPath("$.data.questions[0].answerIndex").value(0))
        .andExpect(jsonPath("$.data.questions[0].explanation").value("alpha nghĩa là một"));

    // Double submit & late progress are rejected
    mockMvc.perform(post("/quiz/submit")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"quizId": "%s", "answers": [0, 1, 2, 3]}
                """.formatted(quizId)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Quiz already submitted"));

    mockMvc.perform(patch("/quiz/" + quizId + "/progress")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"answers": [0]}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Quiz already submitted"));
  }

  @Test
  void shouldSerializeConcurrentSubmitsSoOnlyOneSucceeds() throws Exception {
    String email = "quiz-concurrent@lexi.test";
    Session session = register(email);
    addFourWords(session);

    String userId = jdbcTemplate.queryForObject(
        "SELECT id FROM users WHERE email = ?",
        String.class,
        email);

    when(aiGateway.generate(any(AiRequest.class)))
        .thenReturn(new AiResponse(SAMPLE_AI_QUIZ_JSON));

    String quizId = quizService.generate(userId, null).quizId();

    ExecutorService executor = Executors.newFixedThreadPool(2);
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();

    for (int i = 0; i < 2; i++) {
      futures.add(executor.submit(() -> {
        ready.countDown();
        start.await();
        try {
          quizService.submit(userId, new SubmitQuizRequest(quizId, List.of(0, 1, 2, 3)));
          return true;
        } catch (BadRequestException ex) {
          assertThat(ex.getMessage()).isEqualTo("Quiz already submitted");
          return false;
        }
      }));
    }

    ready.await();
    start.countDown();

    int succeeded = 0;
    for (Future<Boolean> f : futures) {
      if (f.get()) {
        succeeded++;
      }
    }
    executor.shutdown();

    assertThat(succeeded).isEqualTo(1);
  }

  private void addFourWords(Session session) throws Exception {
    addWord(session, "alpha", "one");
    addWord(session, "beta", "two");
    addWord(session, "gamma", "three");
    addWord(session, "delta", "four");
  }

  private void addWord(Session session, String term, String meaning) throws Exception {
    mockMvc.perform(post("/words")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"term": "%s", "meaning": "%s"}
                """.formatted(term, meaning)))
        .andExpect(status().isCreated());
  }

  private record Session(String accessToken, String csrfToken) {}

  private Session register(String email) throws Exception {
    MvcResult result = mockMvc.perform(post("/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"email": "%s", "password": "Password123!"}
                """.formatted(email)))
        .andExpect(status().isCreated())
        .andReturn();

    String accessToken = null;
    String csrfToken = null;
    for (String header : result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)) {
      if (header.startsWith("access_token=")) {
        accessToken = header.substring("access_token=".length(), header.indexOf(';'));
      } else if (header.startsWith("csrf_token=")) {
        csrfToken = header.substring("csrf_token=".length(), header.indexOf(';'));
      }
    }
    return new Session(accessToken, csrfToken);
  }
}
