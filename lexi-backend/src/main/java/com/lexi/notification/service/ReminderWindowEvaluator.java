package com.lexi.notification.service;

import com.lexi.progress.service.StreakCalculator;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Evaluates whether a user's daily reminder is due at {@code now} within the
 * configured downtime backfill window (Section 14.6), handling both user
 * timezones and cross-midnight backfill windows cleanly.
 */
public final class ReminderWindowEvaluator {

  private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

  private ReminderWindowEvaluator() {
  }

  public static Optional<LocalDate> dueLocalDate(
      Instant now,
      String reminderTime,
      String timeZone,
      int backfillWindowMinutes) {
    if (now == null || reminderTime == null || reminderTime.isBlank()) {
      return Optional.empty();
    }

    LocalTime targetTime;
    try {
      targetTime = LocalTime.parse(reminderTime.trim(), HH_MM);
    } catch (DateTimeParseException ex) {
      return Optional.empty();
    }

    ZoneId zone = StreakCalculator.resolveZone(timeZone);
    ZonedDateTime localNow = now.atZone(zone);
    LocalDate today = localNow.toLocalDate();

    // Check today's scheduled slot first
    ZonedDateTime todaySlot = ZonedDateTime.of(today, targetTime, zone);
    if (isWithinBackfillWindow(todaySlot, localNow, backfillWindowMinutes)) {
      return Optional.of(today);
    }

    // Check yesterday's slot in case of a cross-midnight backfill window (e.g. 23:50 -> 00:05)
    LocalDate yesterday = today.minusDays(1);
    ZonedDateTime yesterdaySlot = ZonedDateTime.of(yesterday, targetTime, zone);
    if (isWithinBackfillWindow(yesterdaySlot, localNow, backfillWindowMinutes)) {
      return Optional.of(yesterday);
    }

    return Optional.empty();
  }

  private static boolean isWithinBackfillWindow(
      ZonedDateTime scheduledSlot,
      ZonedDateTime localNow,
      int backfillWindowMinutes) {
    if (localNow.isBefore(scheduledSlot)) {
      return false;
    }
    long minutesLate = Duration.between(scheduledSlot.toInstant(), localNow.toInstant()).toMinutes();
    return minutesLate >= 0 && minutesLate <= backfillWindowMinutes;
  }
}
