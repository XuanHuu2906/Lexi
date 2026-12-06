package com.lexi.notification.controller;

import com.lexi.config.PostgresTestConfig;
import com.lexi.notification.channel.EmailChannel;
import com.lexi.notification.channel.PushChannel;
import com.lexi.notification.service.ReminderDispatcherService;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
    "/sql/push-subscription-schema.sql",
    "/sql/reminder-delivery-schema.sql"
}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS, config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class NotificationAndReminderIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private ReminderDispatcherService dispatcher;

  @MockitoBean
  private PushChannel pushChannel;

  @MockitoBean
  private EmailChannel emailChannel;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'notif-%@lexi.test'");
    jdbcTemplate.update("UPDATE settings SET \"notifyEnabled\" = false WHERE \"userId\" NOT IN (SELECT id FROM users WHERE email LIKE 'notif-%@lexi.test')");
  }

  @Test
  void shouldDeduplicateMultiInstanceSchedulerTrackOutcomesAndExposeNotificationCenter() throws Exception {
    String email = "notif-multi@lexi.test";
    Session session = register(email);
    String userId = findUserId(email);

    jdbcTemplate.update(
        "UPDATE settings SET \"notifyEnabled\" = true, \"reminderTime\" = '20:00', \"timeZone\" = 'Asia/Ho_Chi_Minh' WHERE \"userId\" = ?",
        userId);

    // Subscribe valid HTTPS push endpoint (and verify insecure HTTP is rejected with 400)
    mockMvc.perform(post("/notifications/subscribe")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"endpoint": "http://localhost/bad", "keys": {"p256dh": "k1", "auth": "a1"}}
                """))
        .andExpect(status().isBadRequest());

    mockMvc.perform(post("/notifications/subscribe")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"endpoint": "https://fcm.googleapis.com/fcm/send/test-1", "keys": {"p256dh": "k1", "auth": "a1"}}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.subscribed").value(true));

    when(pushChannel.send(any(), anyString(), anyString(), anyString()))
        .thenReturn(PushChannel.DeliveryOutcome.SENT);
    when(emailChannel.send(anyString(), anyString(), anyString()))
        .thenReturn(EmailChannel.DeliveryOutcome.SENT);

    // Simulate 2 backend instances sweeping the exact same due minute simultaneously
    Instant dueNow = Instant.parse("2026-12-06T13:05:00Z"); // 20:05 in Asia/Ho_Chi_Minh (within 30m backfill)
    ExecutorService executor = Executors.newFixedThreadPool(2);
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Integer>> futures = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      futures.add(executor.submit(() -> {
        ready.countDown();
        start.await();
        return dispatcher.sweepDueReminders(dueNow);
      }));
    }
    ready.await();
    start.countDown();

    int totalDelivered = futures.get(0).get() + futures.get(1).get();
    executor.shutdown();
    assertThat(totalDelivered).isEqualTo(1);

    // Retry 5 minutes later -> still 0 duplicates!
    assertThat(dispatcher.sweepDueReminders(Instant.parse("2026-12-06T13:10:00Z"))).isZero();

    // Verify per-channel outcomes persisted in reminder_deliveries
    String pushStatus = jdbcTemplate.queryForObject(
        "SELECT \"pushStatus\" FROM reminder_deliveries WHERE \"userId\" = ?",
        String.class,
        userId);
    String emailStatus = jdbcTemplate.queryForObject(
        "SELECT \"emailStatus\" FROM reminder_deliveries WHERE \"userId\" = ?",
        String.class,
        userId);
    assertThat(pushStatus).isEqualTo("SENT");
    assertThat(emailStatus).isEqualTo("SENT");

    // Notification center lists 1 unread notification, then mark-read & mark-all-read
    mockMvc.perform(get("/notifications")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.unread").value(1));

    String notifId = jdbcTemplate.queryForObject(
        "SELECT id FROM notifications WHERE \"userId\" = ?",
        String.class,
        userId);

    mockMvc.perform(patch("/notifications/" + notifId + "/read")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.read").value(true));

    mockMvc.perform(patch("/notifications/read-all")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.updated").value(0));

    // Unsubscribe works
    mockMvc.perform(delete("/notifications/subscribe")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
            .cookie(new Cookie("csrf_token", session.csrfToken()))
            .header("X-CSRF-Token", session.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"endpoint": "https://fcm.googleapis.com/fcm/send/test-1"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.unsubscribed").value(true));
  }

  @Test
  void shouldRespectOptOutDisabledAccountAndRemoveDeadPushSubscriptions() throws Exception {
    // 1. Opted-out user
    String optOutEmail = "notif-optout@lexi.test";
    register(optOutEmail);
    String optOutUserId = findUserId(optOutEmail);
    jdbcTemplate.update("UPDATE settings SET \"notifyEnabled\" = false WHERE \"userId\" = ?", optOutUserId);

    assertThat(dispatcher.deliverReminder(optOutUserId, LocalDate.of(2026, 12, 6), Instant.parse("2026-12-06T13:00:00Z")))
        .isFalse();

    // 2. Disabled user
    String disabledEmail = "notif-disabled@lexi.test";
    register(disabledEmail);
    String disabledUserId = findUserId(disabledEmail);
    jdbcTemplate.update("UPDATE settings SET \"notifyEnabled\" = true WHERE \"userId\" = ?", disabledUserId);
    jdbcTemplate.update("UPDATE users SET \"disabledAt\" = NOW() WHERE id = ?", disabledUserId);

    assertThat(dispatcher.deliverReminder(disabledUserId, LocalDate.of(2026, 12, 6), Instant.parse("2026-12-06T13:00:00Z")))
        .isFalse();

    // 3. Dead push subscription (404/410) is automatically removed
    String deadPushEmail = "notif-deadpush@lexi.test";
    Session deadSession = register(deadPushEmail);
    String deadUserId = findUserId(deadPushEmail);
    jdbcTemplate.update("UPDATE settings SET \"notifyEnabled\" = true WHERE \"userId\" = ?", deadUserId);

    mockMvc.perform(post("/notifications/subscribe")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + deadSession.accessToken())
            .cookie(new Cookie("csrf_token", deadSession.csrfToken()))
            .header("X-CSRF-Token", deadSession.csrfToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"endpoint": "https://fcm.googleapis.com/fcm/send/dead-sub", "keys": {"p256dh": "k1", "auth": "a1"}}
                """))
        .andExpect(status().isCreated());

    when(pushChannel.send(any(), anyString(), anyString(), anyString()))
        .thenReturn(PushChannel.DeliveryOutcome.DEAD_SUBSCRIPTION);
    when(emailChannel.send(anyString(), anyString(), anyString()))
        .thenReturn(EmailChannel.DeliveryOutcome.SKIPPED);

    assertThat(dispatcher.deliverReminder(deadUserId, LocalDate.of(2026, 12, 6), Instant.parse("2026-12-06T13:00:00Z")))
        .isTrue();

    Integer remainingSubs = jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM push_subscriptions WHERE \"userId\" = ?",
        Integer.class,
        deadUserId);
    assertThat(remainingSubs).isZero();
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
