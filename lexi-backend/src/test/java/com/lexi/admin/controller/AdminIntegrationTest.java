package com.lexi.admin.controller;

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
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    "/sql/toeic-word-schema.sql",
    "/sql/conversation-scenario-schema.sql",
    "/sql/audit-log-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class AdminIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private JsonMapper jsonMapper;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM audit_logs WHERE \"adminEmail\" LIKE 'adm-%@lexi.test'");
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'adm-%@lexi.test'");
    jdbcTemplate.update("DELETE FROM toeic_words WHERE term IN ('assurance', 'compliance', 'formula')");
    jdbcTemplate.update("DELETE FROM conversation_scenarios WHERE name LIKE 'Airport Check-in%'");
  }

  @Test
  void shouldEnforceAdminRoleLockImmediatelyRevokeRefreshAndAudit() throws Exception {
    Session admin = registerAndPromoteAdmin("adm-boss@lexi.test");
    Session learner = register("adm-learner@lexi.test");
    String adminId = findUserId("adm-boss@lexi.test");
    String learnerId = findUserId("adm-learner@lexi.test");

    // Learner cannot access admin endpoints -> 403
    mockMvc.perform(get("/admin/overview")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + learner.accessToken()))
        .andExpect(status().isForbidden());

    // Admin cannot self-lock -> 403
    mockMvc.perform(post("/admin/users/" + adminId + "/lock")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"reason": "self lock attempt"}
                """))
        .andExpect(status().isForbidden());

    // Admin locks learner -> 201, refresh revoked, and learner's next request fails immediately!
    mockMvc.perform(post("/admin/users/" + learnerId + "/lock")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"reason": "Spam abuse"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.disabledReason").value("Spam abuse"));

    Integer activeRefreshTokens = jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM refresh_tokens WHERE \"userId\" = ? AND \"revokedAt\" IS NULL",
        Integer.class,
        learnerId);
    assertThat(activeRefreshTokens).isZero();

    // Locked learner's existing JWT is rejected immediately on protected endpoint
    mockMvc.perform(get("/users/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + learner.accessToken()))
        .andExpect(status().isUnauthorized());

    // Unlock restores access
    mockMvc.perform(post("/admin/users/" + learnerId + "/unlock")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"reason": "Appeal approved"}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.disabledAt").doesNotExist());

    mockMvc.perform(get("/users/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + learner.accessToken()))
        .andExpect(status().isOk());

    // Audit trail recorded both LOCK and UNLOCK
    mockMvc.perform(get("/admin/audit").param("admin", "adm-boss@lexi.test")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2));
  }

  @Test
  void shouldPreviewWithoutWriteCommitImportExportCsvAndManageScenarios() throws Exception {
    Session admin = registerAndPromoteAdmin("adm-content@lexi.test");

    // CSV preview (commit=false) -> ZERO writes to toeic_words and ZERO audit logs!
    mockMvc.perform(post("/admin/words/import")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "text": "assurance;sự đảm bảo;office\\ncompliance;=sự tuân thủ;legal\\nassurance;trùng;office",
                  "commit": false
                }
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.committed").value(false))
        .andExpect(jsonPath("$.data.added").value(0))
        .andExpect(jsonPath("$.data.rows[0].ok").value(true))
        .andExpect(jsonPath("$.data.rows[2].ok").value(false));

    Integer wordsAfterPreview = jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM toeic_words WHERE term IN ('assurance', 'compliance')",
        Integer.class);
    assertThat(wordsAfterPreview).isZero();

    // CSV commit=true -> inserts 2 valid words
    mockMvc.perform(post("/admin/words/import")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "text": "assurance;sự đảm bảo;office\\ncompliance;=sự tuân thủ;legal",
                  "commit": true
                }
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.committed").value(true))
        .andExpect(jsonPath("$.data.added").value(2));

    // Export CSV neutralizes formula injection (=sự tuân thủ -> '=sự tuân thủ)
    mockMvc.perform(get("/admin/words/export")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.csv").value(org.hamcrest.Matchers.containsString("'=sự tuân thủ")));

    // Scenario create -> toggle -> duplicate (hidden) -> delete
    MvcResult createdScenario = mockMvc.perform(post("/admin/scenarios")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "name": "Airport Check-in",
                  "description": "Checking luggage at the counter",
                  "roleHint": "Airline agent",
                  "difficulty": "MEDIUM"
                }
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.enabled").value(true))
        .andReturn();

    String scenarioId = jsonMapper.readTree(createdScenario.getResponse().getContentAsString())
        .path("data").path("id").asString();

    mockMvc.perform(post("/admin/scenarios/" + scenarioId + "/toggle")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.enabled").value(false));

    mockMvc.perform(post("/admin/scenarios/" + scenarioId + "/duplicate")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.name").value("Airport Check-in (bản sao)"))
        .andExpect(jsonPath("$.data.enabled").value(false));

    // Admin overview returns counts
    mockMvc.perform(get("/admin/overview")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalWords").isNumber())
        .andExpect(jsonPath("$.data.totalScenarios").isNumber());

    mockMvc.perform(delete("/admin/scenarios/" + scenarioId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
            .cookie(new Cookie("csrf_token", admin.csrfToken()))
            .header("X-CSRF-Token", admin.csrfToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.deleted").value(true));
  }

  private String findUserId(String email) {
    return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", String.class, email);
  }

  private Session registerAndPromoteAdmin(String email) throws Exception {
    Session s = register(email);
    jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", email);
    return s;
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
