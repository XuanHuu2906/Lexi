package com.lexi.words.controller;

import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.error.AiRateLimitException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.config.PostgresTestConfig;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
    "/sql/setting-topics-schema.sql",
    "/sql/toeic-word-schema.sql",
    "/sql/grammar-rule-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class Phase8aAiEndpointsIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private AiGateway aiGateway;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'ai8a-%@lexi.test'");
    jdbcTemplate.update("DELETE FROM toeic_words WHERE term IN ('negotiate', 'bargain')");
  }

  @Test
  void shouldAllowPublicWordLookupWithoutAuthOrCsrf() throws Exception {
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "term": "serendipity",
          "partOfSpeech": "noun",
          "phonetic": "/ˌserənˈdɪpəti/",
          "meaning": "sự tình cờ may mắn",
          "meaningEn": "finding valuable things by chance",
          "examples": [{"en": "It was pure serendipity.", "vi": "Đó là sự tình cờ thuần túy."}],
          "synonyms": ["fortune"],
          "antonyms": ["misfortune"],
          "contextNote": "Thường dùng trong ngữ cảnh tích cực."
        }
        """));

    mockMvc.perform(post("/words/lookup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"term": "serendipity", "level": "B2"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.term").value("serendipity"))
        .andExpect(jsonPath("$.data.meaning").value("sự tình cờ may mắn"));
  }

  @Test
  void shouldMapAiRateLimitTo429OnLookup() throws Exception {
    when(aiGateway.generate(any(AiRequest.class)))
        .thenThrow(new AiRateLimitException("Rate limit exceeded"));

    mockMvc.perform(post("/words/lookup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"term": "serendipity"}
                """))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.statusCode").value(429));
  }

  @Test
  void shouldIsolatePartialFailuresInPublicLookupBatch() throws Exception {
    when(aiGateway.generate(any(AiRequest.class))).thenAnswer(invocation -> {
      AiRequest req = invocation.getArgument(0);
      if (req.userPrompt().contains("sincerely")) {
        throw new AiProviderException("provider hiccup", 502);
      }
      return new AiResponse("""
          {
            "term": "infinitely",
            "partOfSpeech": "adverb",
            "phonetic": "/ˈɪnfɪnətli/",
            "meaning": "vô cùng",
            "meaningEn": "to a very great extent",
            "examples": [],
            "synonyms": [],
            "antonyms": [],
            "contextNote": ""
          }
          """);
    });

    mockMvc.perform(post("/words/lookup-batch")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "(A) infinitely (B) sincerely"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.items.length()").value(2))
        .andExpect(jsonPath("$.data.items[0].term").value("infinitely"))
        .andExpect(jsonPath("$.data.items[0].result.meaning").value("vô cùng"))
        .andExpect(jsonPath("$.data.items[0].error").doesNotExist())
        .andExpect(jsonPath("$.data.items[1].term").value("sincerely"))
        .andExpect(jsonPath("$.data.items[1].result").doesNotExist())
        .andExpect(jsonPath("$.data.items[1].error").value("Lookup failed"));
  }

  @Test
  void shouldReturn400WhenLookupBatchHasNoValidWords() throws Exception {
    mockMvc.perform(post("/words/lookup-batch")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "(A) (B) 1."}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.message").value("No words found to look up"));
  }

  @Test
  void shouldQuickAddWordTagToeicSynonymsAndPersistSynonyms() throws Exception {
    Session session = register("ai8a-quickadd@lexi.test");
    jdbcTemplate.update(
        "INSERT INTO toeic_words (id, term, \"createdAt\", \"updatedAt\") VALUES ('tw-1', 'negotiate', NOW(), NOW()), ('tw-2', 'bargain', NOW(), NOW())");

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "word": "negotiate",
          "synonyms": [
            {"word": "haggle", "meaning": "mặc cả"},
            {"word": "bargain", "meaning": "thương lượng"}
          ]
        }
        """));

    mockMvc.perform(post("/words/quick-add")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "negotiate: đàm phán", "topic": "business"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.word.term").value("negotiate"))
        .andExpect(jsonPath("$.data.isToeicTerm").value(true))
        .andExpect(jsonPath("$.data.synonyms[0].word").value("bargain"))
        .andExpect(jsonPath("$.data.synonyms[0].isToeic").value(true))
        .andExpect(jsonPath("$.data.synonyms[1].word").value("haggle"))
        .andExpect(jsonPath("$.data.synonyms[1].isToeic").value(false))
        .andExpect(jsonPath("$.data.word.synonyms[0]").value("bargain"));

    // Duplicate quick-add must 409 BEFORE spending an AI call
    org.mockito.Mockito.reset(aiGateway);
    mockMvc.perform(post("/words/quick-add")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "negotiate: đàm phán"}
                """))
        .andExpect(status().isConflict());
    verify(aiGateway, never()).generate(any());
  }

  @Test
  void shouldGenerateAndAppendExamplesToOwnedWord() throws Exception {
    Session session = register("ai8a-word-ex@lexi.test");

    MvcResult created = mockMvc.perform(post("/words")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"term": "resilient", "meaning": "kiên cường", "examples": ["Initial example"]}
                """))
        .andExpect(status().isCreated())
        .andReturn();

    String wordId = jdbcTemplate.queryForObject(
        "SELECT w.id FROM words w JOIN users u ON u.id = w.\"userId\" WHERE u.email = ? AND w.term = ?",
        String.class,
        "ai8a-word-ex@lexi.test",
        "resilient");
    assertThat(wordId).isNotBlank();

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "word": "resilient",
          "examples": [
            {"en": "She is resilient.", "vi": "Cô ấy rất kiên cường."}
          ]
        }
        """));

    mockMvc.perform(post("/words/" + wordId + "/examples")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"count": 1}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.generated[0].en").value("She is resilient."))
        .andExpect(jsonPath("$.data.word.examples.length()").value(2))
        .andExpect(jsonPath("$.data.word.examples[1]").value("She is resilient. — Cô ấy rất kiên cường."));
  }

  @Test
  void shouldPreviewGrammarAppendExamplesAndClassifySmartInput() throws Exception {
    Session session = register("ai8a-grammar@lexi.test");

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "isValid": true,
          "title": "Adjective before Noun",
          "formula": "adj + noun",
          "explanation": "Tính từ đứng trước danh từ để bổ nghĩa",
          "examples": ["a big house — một ngôi nhà lớn"]
        }
        """));

    mockMvc.perform(post("/grammar/preview")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"rule": "tính từ đứng trước danh từ"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.formula").value("adj + noun"));

    mockMvc.perform(post("/grammar")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "title": "Adjective before Noun",
                  "formula": "adj + noun",
                  "explanation": "Tính từ đứng trước danh từ",
                  "examples": ["a big house — một ngôi nhà lớn"]
                }
                """))
        .andExpect(status().isCreated());

    String ruleId = jdbcTemplate.queryForObject(
        "SELECT g.id FROM grammar_rules g JOIN users u ON u.id = g.\"userId\" WHERE u.email = ?",
        String.class,
        "ai8a-grammar@lexi.test");

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "examples": ["a fast car — một chiếc xe nhanh"]
        }
        """));

    mockMvc.perform(post("/grammar/" + ruleId + "/examples")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"count": 1}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.generated[0]").value("a fast car — một chiếc xe nhanh"))
        .andExpect(jsonPath("$.data.rule.examples.length()").value(2));

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "type": "vocabulary",
          "confidence": 0.92,
          "term": "design",
          "meaning": "thiết kế",
          "rule": "",
          "reason": "Định dạng từ vựng"
        }
        """));

    mockMvc.perform(post("/smart-input/classify")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "design: thiết kế"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.type").value("vocabulary"))
        .andExpect(jsonPath("$.data.term").value("design"));
  }

  private record Session(String accessToken, String csrfToken) {}

  private Session register(String email) throws Exception {
    MvcResult result = mockMvc.perform(post("/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "email": "%s",
                  "password": "Password123!"
                }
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
    assertThat(accessToken).isNotBlank();
    assertThat(csrfToken).isNotBlank();
    return new Session(accessToken, csrfToken);
  }
}
