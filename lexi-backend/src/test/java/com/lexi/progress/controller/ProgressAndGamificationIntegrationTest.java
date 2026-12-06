package com.lexi.progress.controller;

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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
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
    "/sql/quiz-result-schema.sql",
    "/sql/conversation-log-schema.sql",
    "/sql/badge-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class ProgressAndGamificationIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'prog-%@lexi.test'");
    jdbcTemplate.update("DELETE FROM badges WHERE code IN ('first_word', 'quiz_perfect', 'streak_7')");
  }

  @Test
  void shouldKeepGetStreakStrictlyReadOnlyAndNeverDrainFreeze() throws Exception {
    String email = "prog-freeze@lexi.test";
    Session session = register(email);
    String userId = findUserId(email);

    // Simulate a streak with 1 missed day and 2 freezes
    jdbcTemplate.update(
        """
            UPDATE streaks
            SET "currentStreak" = 5,
                "longestStreak" = 5,
                "streakFreezes" = 2,
                "lastActiveDate" = (CURRENT_DATE - INTERVAL '2 days')
            WHERE "userId" = ?
            """,
        userId);

    // Call GET /streak 3 times -> must NEVER mutate streakFreezes or lastActiveDate!
    for (int i = 0; i < 3; i++) {
      mockMvc.perform(get("/streak")
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.currentStreak").value(5))
          .andExpect(jsonPath("$.data.streakFreezes").value(2));
    }

    Integer freezesInDb = jdbcTemplate.queryForObject(
        "SELECT \"streakFreezes\" FROM streaks WHERE \"userId\" = ?",
        Integer.class,
        userId);
    assertThat(freezesInDb).isEqualTo(2);
  }

  @Test
  void shouldUpdateStreakOnReviewGoalMetAndNotDoubleIncrement() throws Exception {
    String email = "prog-activity@lexi.test";
    Session session = register(email);
    String userId = findUserId(email);

    // Set dailyGoal = 1 so reviewing 1 word meets today's goal
    jdbcTemplate.update(
        "UPDATE settings SET \"dailyGoal\" = 1, \"timeZone\" = 'Asia/Ho_Chi_Minh' WHERE \"userId\" = ?",
        userId);

    String w1 = createWord(session, "resilient", "kiên cường", "personality");
    String w2 = createWord(session, "negotiate", "đàm phán", "business");

    // Review word 1 -> meets dailyGoal=1 -> streak becomes 1
    reviewWord(session, w1, "good");
    mockMvc.perform(get("/streak")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.currentStreak").value(1))
        .andExpect(jsonPath("$.data.longestStreak").value(1))
        .andExpect(jsonPath("$.data.today.wordsReviewed").value(1))
        .andExpect(jsonPath("$.data.today.goalMet").value(true));

    // Review word 2 same day -> streak MUST stay 1 (no double increment)
    reviewWord(session, w2, "forgot");
    mockMvc.perform(get("/streak")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.currentStreak").value(1))
        .andExpect(jsonPath("$.data.today.wordsReviewed").value(2));

    // Stats overview & weakness reflect the 2 reviews (1 GOOD, 1 AGAIN -> 50% retention)
    mockMvc.perform(get("/stats/overview").param("period", "week")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.period").value("week"))
        .andExpect(jsonPath("$.data.totalWords").value(2))
        .andExpect(jsonPath("$.data.reviewsCount").value(2))
        .andExpect(jsonPath("$.data.retentionRate").value(50))
        .andExpect(jsonPath("$.data.activeDays").value(1));

    mockMvc.perform(get("/stats/weakness")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.weakTopics[0].topic").value("business"))
        .andExpect(jsonPath("$.data.weakTopics[0].accuracy").value(0))
        .andExpect(jsonPath("$.data.weakWords[0].term").value("negotiate"))
        .andExpect(jsonPath("$.data.weakWords[0].fails").value(1));
  }

  @Test
  void shouldAwardBadgesIdempotently() throws Exception {
    String email = "prog-badges@lexi.test";
    Session session = register(email);
    createWord(session, "serendipity", "tình cờ may mắn", "life");

    jdbcTemplate.update(
        """
            INSERT INTO badges (id, code, name, description, condition, icon, "createdAt")
            VALUES
              ('b-1', 'first_word', 'First Word', 'Add your first word', 'words >= 1', 'star', NOW()),
              ('b-2', 'streak_7', '7-Day Streak', 'Keep a 7-day streak', 'streak >= 7', 'flame', NOW())
            """);

    // First call awards first_word
    mockMvc.perform(get("/badges")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.newlyEarned.length()").value(1))
        .andExpect(jsonPath("$.data.newlyEarned[0]").value("first_word"))
        .andExpect(jsonPath("$.data.badges[0].earned").value(true))
        .andExpect(jsonPath("$.data.badges[1].earned").value(false));

    // Second call is idempotent: newlyEarned is empty, still earned=true
    mockMvc.perform(get("/badges")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.newlyEarned.length()").value(0))
        .andExpect(jsonPath("$.data.badges[0].earned").value(true));
  }

  private String createWord(Session session, String term, String meaning, String topic) throws Exception {
    mockMvc.perform(post("/words")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"term": "%s", "meaning": "%s", "topic": "%s"}
                """.formatted(term, meaning, topic)))
        .andExpect(status().isCreated());
    return jdbcTemplate.queryForObject(
        "SELECT id FROM words WHERE term = ? ORDER BY \"createdAt\" DESC LIMIT 1",
        String.class,
        term);
  }

  private void reviewWord(Session session, String wordId, String rating) throws Exception {
    mockMvc.perform(post("/review/answer")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"wordId": "%s", "rating": "%s"}
                """.formatted(wordId, rating)))
        .andExpect(status().isCreated());
  }

  private String findUserId(String email) {
    return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", String.class, email);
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
