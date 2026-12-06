package com.lexi.notification.service;

import com.lexi.common.error.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PushEndpointAndWindowTest {

  @Test
  void shouldAcceptValidHttpsPushEndpoint() {
    String url = "https://fcm.googleapis.com/fcm/send/abc123";
    assertThat(PushEndpointValidator.validate(url)).isEqualTo(url);
  }

  @Test
  void shouldRejectHttpAndPrivateOrLoopbackHosts() {
    for (String bad : new String[]{
        "http://fcm.googleapis.com/fcm/send/abc",
        "https://localhost/push",
        "https://127.0.0.1/push",
        "https://169.254.169.254/latest/meta-data",
        "https://10.0.0.5/internal",
        "https://192.168.1.10/push",
        "https://172.16.0.1/push"
    }) {
      assertThatThrownBy(() -> PushEndpointValidator.validate(bad))
          .as("Expected rejection for %s", bad)
          .isInstanceOf(BadRequestException.class);
    }
  }

  @Test
  void shouldMatchReminderWithinBackfillWindowAndSkipStaleOrFuture() {
    // 20:00 in Asia/Ho_Chi_Minh (UTC+7) == 13:00 UTC
    Instant exact = Instant.parse("2026-12-06T13:00:00Z");
    Instant late15m = Instant.parse("2026-12-06T13:15:00Z");
    Instant stale45m = Instant.parse("2026-12-06T13:45:00Z");
    Instant early = Instant.parse("2026-12-06T12:59:00Z");

    assertThat(ReminderWindowEvaluator.dueLocalDate(exact, "20:00", "Asia/Ho_Chi_Minh", 30))
        .contains(LocalDate.of(2026, 12, 6));
    assertThat(ReminderWindowEvaluator.dueLocalDate(late15m, "20:00", "Asia/Ho_Chi_Minh", 30))
        .contains(LocalDate.of(2026, 12, 6));
    assertThat(ReminderWindowEvaluator.dueLocalDate(stale45m, "20:00", "Asia/Ho_Chi_Minh", 30))
        .isEmpty();
    assertThat(ReminderWindowEvaluator.dueLocalDate(early, "20:00", "Asia/Ho_Chi_Minh", 30))
        .isEmpty();
  }

  @Test
  void shouldHandleCrossMidnightBackfillWindow() {
    // 23:50 UTC on Dec 6, checked at 00:05 UTC on Dec 7 -> 15 min late -> dueLocalDate is Dec 6
    Instant afterMidnight = Instant.parse("2026-12-07T00:05:00Z");
    Optional<LocalDate> due = ReminderWindowEvaluator.dueLocalDate(afterMidnight, "23:50", "UTC", 30);

    assertThat(due).contains(LocalDate.of(2026, 12, 6));
  }
}
