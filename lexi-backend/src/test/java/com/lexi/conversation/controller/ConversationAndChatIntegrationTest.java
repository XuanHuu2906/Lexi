package com.lexi.conversation.controller;

import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.common.error.ConflictException;
import com.lexi.config.PostgresTestConfig;
import com.lexi.conversation.service.ConversationService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
    "/sql/conversation-log-schema.sql",
    "/sql/chat-thread-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class ConversationAndChatIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private ConversationService conversationService;

  @Autowired
  private JsonMapper jsonMapper;

  @MockitoBean
  private AiGateway aiGateway;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'convchat-%@lexi.test'");
  }

  @Test
  void shouldRunFullConversationLifecycleAndNeverAppendHalfTurnOnAiError() throws Exception {
    Session session = register("convchat-flow@lexi.test");

    when(aiGateway.generate(any(AiRequest.class)))
        .thenReturn(new AiResponse("Welcome! Table for two?"));

    MvcResult startRes = mockMvc.perform(post("/conversation/start")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"scenario": "Ordering food at a restaurant"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.status").value("ACTIVE"))
        .andExpect(jsonPath("$.data.opening").value("Welcome! Table for two?"))
        .andReturn();

    String conversationId = jsonMapper.readTree(startRes.getResponse().getContentAsString())
        .path("data").path("id").asString();

    // AI fails on reply -> must return 502 and leave transcript with only opening (1 entry)
    when(aiGateway.generate(any(AiRequest.class)))
        .thenThrow(new AiProviderException("Provider down", 502));

    mockMvc.perform(post("/conversation/" + conversationId + "/reply")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"message": "Yes, please."}
                """))
        .andExpect(status().isBadGateway());

    mockMvc.perform(get("/conversation/" + conversationId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.transcript.length()").value(1));

    // Successful reply -> appends user + assistant (3 entries total)
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "reply": "Right this way! Would you like to see the menu?",
          "feedback": "Câu ngắn gọn và lịch sự.",
          "suggestion": "Yes, a table for two, please."
        }
        """));

    mockMvc.perform(post("/conversation/" + conversationId + "/reply")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"message": "Yes, please."}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.reply").value("Right this way! Would you like to see the menu?"));

    // End conversation -> returns summary and marks COMPLETED
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "strengths": "Phản hồi lịch sự, đúng ngữ cảnh.",
          "weaknesses": "Câu còn hơi ngắn.",
          "overall": "Rất tốt, tiếp tục luyện tập!"
        }
        """));

    mockMvc.perform(post("/conversation/" + conversationId + "/end")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.summary.overall").value("Rất tốt, tiếp tục luyện tập!"));

    // GET detail shows 3 transcript entries + parsed feedback
    mockMvc.perform(get("/conversation/" + conversationId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("COMPLETED"))
        .andExpect(jsonPath("$.data.transcript.length()").value(3))
        .andExpect(jsonPath("$.data.feedback.strengths").value("Phản hồi lịch sự, đúng ngữ cảnh."));

    // Reply or end after COMPLETED returns 400
    mockMvc.perform(post("/conversation/" + conversationId + "/reply")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"message": "One more thing"}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("This conversation has ended"));

    // List conversations returns 1 item
    mockMvc.perform(get("/conversation")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(1))
        .andExpect(jsonPath("$.data[0].id").value(conversationId));
  }

  @Test
  void shouldRejectConcurrentConversationRepliesWithConflict() throws Exception {
    String email = "convchat-concurrent@lexi.test";
    register(email);
    String userId = jdbcTemplate.queryForObject(
        "SELECT id FROM users WHERE email = ?",
        String.class,
        email);

    when(aiGateway.generate(any(AiRequest.class)))
        .thenReturn(new AiResponse("Hello there!"));
    String conversationId = conversationService.start(userId, "Coffee shop").id();

    CountDownLatch bothInAi = new CountDownLatch(2);
    when(aiGateway.generate(any(AiRequest.class))).thenAnswer(inv -> {
      bothInAi.countDown();
      bothInAi.await();
      return new AiResponse("""
          {
            "reply": "Sure, one latte coming up!",
            "feedback": "Tự nhiên.",
            "suggestion": ""
          }
          """);
    });

    ExecutorService executor = Executors.newFixedThreadPool(2);
    List<Future<String>> futures = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      final int turn = i;
      futures.add(executor.submit(() -> {
        try {
          conversationService.reply(userId, conversationId, "Message " + turn);
          return "OK";
        } catch (ConflictException ex) {
          return "CONFLICT";
        }
      }));
    }

    List<String> outcomes = new ArrayList<>();
    for (Future<String> f : futures) {
      outcomes.add(f.get());
    }
    executor.shutdown();

    assertThat(outcomes).containsExactlyInAnyOrder("OK", "CONFLICT");
    assertThat(conversationService.get(userId, conversationId).transcript()).hasSize(3);
  }

  @Test
  void shouldCrudChatThreadsWithOwnershipAndKindFilter() throws Exception {
    Session alice = register("convchat-alice@lexi.test");
    Session bob = register("convchat-bob@lexi.test");

    MvcResult created = mockMvc.perform(post("/chat/threads")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken())
            .cookie(new Cookie("csrf_token", alice.csrfToken()))
            .header("X-CSRF-Token", alice.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "kind": "TUTOR",
                  "title": "Lạm phát là gì?",
                  "messages": [{"role": "user", "content": "Lạm phát là gì?"}]
                }
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.kind").value("TUTOR"))
        .andExpect(jsonPath("$.data.title").value("Lạm phát là gì?"))
        .andReturn();

    String threadId = jsonMapper.readTree(created.getResponse().getContentAsString())
        .path("data").path("id").asString();

    // List by kind
    mockMvc.perform(get("/chat/threads").param("kind", "TUTOR")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(1))
        .andExpect(jsonPath("$.data[0].id").value(threadId))
        .andExpect(jsonPath("$.data[0].messages").doesNotExist());

    mockMvc.perform(get("/chat/threads").param("kind", "GRAMMAR")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(0));

    // Bob cannot view Alice's thread
    mockMvc.perform(get("/chat/threads/" + threadId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + bob.accessToken()))
        .andExpect(status().isNotFound());

    // Alice updates thread transcript & title
    mockMvc.perform(patch("/chat/threads/" + threadId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken())
            .cookie(new Cookie("csrf_token", alice.csrfToken()))
            .header("X-CSRF-Token", alice.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "title": "Lạm phát (updated)",
                  "messages": [
                    {"role": "user", "content": "Lạm phát là gì?"},
                    {"role": "assistant", "content": "Inflation"}
                  ]
                }
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("Lạm phát (updated)"));

    mockMvc.perform(get("/chat/threads/" + threadId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.messages.length()").value(2));

    // Alice deletes thread
    mockMvc.perform(delete("/chat/threads/" + threadId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken())
            .cookie(new Cookie("csrf_token", alice.csrfToken()))
            .header("X-CSRF-Token", alice.csrfToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(threadId));

    mockMvc.perform(get("/chat/threads/" + threadId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.accessToken()))
        .andExpect(status().isNotFound());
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
