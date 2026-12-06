package com.lexi.skills.controller;

import com.lexi.ai.error.AiProviderException;
import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.common.error.UnprocessableEntityException;
import com.lexi.config.PostgresTestConfig;
import com.lexi.skills.pronunciation.AzureAssessment;
import com.lexi.skills.pronunciation.AzureWordScore;
import com.lexi.skills.pronunciation.PronunciationAssessor;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
@Sql(scripts = {
    "/sql/user-repository-schema.sql",
    "/sql/auth-refresh-tokens.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class SkillsAndPronunciationIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @MockitoBean
  private AiGateway aiGateway;

  @MockitoBean
  private PronunciationAssessor pronunciationAssessor;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'skills-%@lexi.test'");
  }

  @Test
  void shouldHandleWritingDictationGrammarQaTutorAndContextEndpoints() throws Exception {
    Session session = register("skills-all@lexi.test");

    // 1. Writing grade
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "correctedText": "I go to school every day.",
          "issues": [{"original": "goes", "correction": "go", "explanation": "Chủ ngữ I dùng go", "type": "grammar"}],
          "overallComment": "Khá tốt!",
          "score": 8.5
        }
        """));
    mockMvc.perform(post("/writing/grade")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"text": "I goes to school every day."}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.score").value(8.5));

    // 2. Dictation generate & explain
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {"sentences": ["The train arrives at noon."]}
        """));
    mockMvc.perform(post("/dictation/generate")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"level": "B1", "count": 1, "topics": ["travel"]}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.sentences[0]").value("The train arrives at noon."));

    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {"feedback": "Bạn bị thiếu âm 's' cuối từ arrives."}
        """));
    mockMvc.perform(post("/dictation/explain")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"reference": "The train arrives at noon.", "attempt": "The train arrive at noon."}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.feedback").value("Bạn bị thiếu âm 's' cuối từ arrives."));

    // 3. Grammar Q&A
    when(aiGateway.generate(any(AiRequest.class)))
        .thenReturn(new AiResponse("Thì hiện tại hoàn thành dùng cho hành động kéo dài đến hiện tại."));
    mockMvc.perform(post("/grammar-qa/ask")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"question": "Khi nào dùng hiện tại hoàn thành?"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.answer").isNotEmpty());

    // 4. Tutor Ask
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "answer": "Lạm phát trong tiếng Anh là **inflation**.",
          "words": [{"term": "inflation", "meaning": "lạm phát"}],
          "grammar": []
        }
        """));
    mockMvc.perform(post("/tutor/ask")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"question": "Lạm phát tiếng Anh là gì?"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.words[0].term").value("inflation"));

    // 5. Context Analyze
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "highlights": [{"word": "ubiquitous", "meaning": "có mặt khắp nơi", "reason": "Từ vựng C1"}],
          "note": "Có 1 từ nâng cao."
        }
        """));
    mockMvc.perform(post("/context/analyze")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"passage": "Smartphones are ubiquitous today.", "level": "B1"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.highlights[0].word").value("ubiquitous"));
  }

  @Test
  void shouldHandlePronunciationTextFallbackAzurePathAndInvalidAudio() throws Exception {
    Session session = register("skills-pron@lexi.test");

    // 1. Missing both audio and recognizedText -> 400
    mockMvc.perform(multipart("/pronunciation/score")
            .param("referenceText", "Hello world")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isBadRequest());

    // 2. Text fallback -> 201
    when(aiGateway.generate(any(AiRequest.class))).thenReturn(new AiResponse("""
        {
          "score": 88,
          "transcriptHeard": "hello word",
          "mispronounced": ["world"],
          "feedback": "Chú ý âm /l/ trong từ world."
        }
        """));
    mockMvc.perform(multipart("/pronunciation/score")
            .param("referenceText", "Hello world")
            .param("recognizedText", "hello word")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.score").value(88.0))
        .andExpect(jsonPath("$.data.mispronounced[0]").value("world"));

    // 3. Audio uploaded with Azure unconfigured -> 503
    when(pronunciationAssessor.isConfigured()).thenReturn(false);
    MockMultipartFile fakeAudio = new MockMultipartFile(
        "audio", "sample.wav", "audio/wav", new byte[]{1, 2, 3, 4});
    mockMvc.perform(multipart("/pronunciation/score")
            .file(fakeAudio)
            .param("referenceText", "Hello world")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isServiceUnavailable());

    // 4. Audio uploaded with invalid WAV -> 422
    when(pronunciationAssessor.isConfigured()).thenReturn(true);
    when(pronunciationAssessor.assess(any(), anyString()))
        .thenThrow(new UnprocessableEntityException("Invalid WAV: expected 16 kHz mono 16-bit PCM"));
    mockMvc.perform(multipart("/pronunciation/score")
            .file(fakeAudio)
            .param("referenceText", "Hello world")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isUnprocessableContent());

    // 5. Azure succeeds, LLM feedback fails -> deterministic Vietnamese fallback still returns 201!
    org.mockito.Mockito.doReturn(new AzureAssessment(
        90.0, 85.0, 100.0, 89.0, "Hello world",
        List.of(new AzureWordScore("world", 60.0, "Mispronunciation"))))
        .when(pronunciationAssessor).assess(any(), anyString());
    when(aiGateway.generate(any(AiRequest.class)))
        .thenThrow(new AiProviderException("LLM timeout", 502));

    mockMvc.perform(multipart("/pronunciation/score")
            .file(fakeAudio)
            .param("referenceText", "Hello world")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.score").value(89.0))
        .andExpect(jsonPath("$.data.mispronounced[0]").value("world"))
        .andExpect(jsonPath("$.data.feedback").value(org.hamcrest.Matchers.containsString("Điểm phát âm 89/100")));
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
