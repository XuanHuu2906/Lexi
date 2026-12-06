package com.lexi.progress.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * Pure, deterministic streak calculation with timezone awareness and
 * single-consumption freeze semantics.
 */
public final class StreakCalculator {

  public record StreakState(
      int currentStreak,
      int longestStreak,
      int streakFreezes,
      LocalDate lastActiveLocalDate
  ) {
  }

  public record StreakTransition(
      StreakState nextState,
      boolean changed
  ) {
  }

  public record ReadOnlyStreakView(
      int effectiveCurrentStreak,
      int longestStreak,
      int streakFreezes,
      LocalDate lastActiveLocalDate
  ) {
  }

  private StreakCalculator() {
  }

  public static ZoneId resolveZone(String timeZone) {
    if (timeZone == null || timeZone.isBlank()) {
      return ZoneOffset.UTC;
    }
    try {
      return ZoneId.of(timeZone.trim());
    } catch (Exception ex) {
      return ZoneOffset.UTC;
    }
  }

  public static LocalDate localDateOf(Instant instant, ZoneId zone) {
    return instant.atZone(zone).toLocalDate();
  }

  /**
   * Computes the UTC {@link LocalDateTime} corresponding to the start of
   * {@code localDate} in {@code zone} (DST-safe via {@code atStartOfDay(zone)}).
   */
  public static LocalDateTime startOfLocalDayUtc(LocalDate localDate, ZoneId zone) {
    Instant startInstant = localDate.atStartOfDay(zone).toInstant();
    return LocalDateTime.ofInstant(startInstant, ZoneOffset.UTC);
  }

  /**
   * Read-only view for {@code GET /streak}: never mutates state and never
   * consumes freezes. If the user has missed more days than their freezes can
   * cover, reports an effective currentStreak of 0.
   */
  public static ReadOnlyStreakView evaluateReadOnly(StreakState current, LocalDate todayLocal) {
    if (current.lastActiveLocalDate() == null) {
      return new ReadOnlyStreakView(0, current.longestStreak(), current.streakFreezes(), null);
    }

    long gap = ChronoUnit.DAYS.between(current.lastActiveLocalDate(), todayLocal);
    if (gap <= 1) {
      return new ReadOnlyStreakView(
          current.currentStreak(),
          current.longestStreak(),
          current.streakFreezes(),
          current.lastActiveLocalDate());
    }

    long missedDays = gap - 1;
    int effectiveStreak = current.streakFreezes() >= missedDays
        ? current.currentStreak()
        : 0;

    return new ReadOnlyStreakView(
        effectiveStreak,
        current.longestStreak(),
        current.streakFreezes(),
        current.lastActiveLocalDate());
  }

  /**
   * Activity-driven transition when today's daily goal is met.
   * <ul>
   *   <li>Same local date (or backward timezone shift where gap &lt;= 0): no-op.</li>
   *   <li>Consecutive day (gap == 1): increments streak by 1.</li>
   *   <li>Missed days (gap &gt;= 2): consumes {@code gap - 1} freezes once if available
   *       and advances {@code lastActiveLocalDate} to {@code todayLocal} so those
   *       missed days can never be charged again; otherwise resets streak to 1.</li>
   * </ul>
   */
  public static StreakTransition applyGoalMet(StreakState current, LocalDate todayLocal) {
    LocalDate last = current.lastActiveLocalDate();
    if (last != null) {
      long gap = ChronoUnit.DAYS.between(last, todayLocal);
      if (gap <= 0) {
        return new StreakTransition(current, false);
      }

      int nextStreak;
      int nextFreezes = current.streakFreezes();
      if (gap == 1) {
        nextStreak = current.currentStreak() + 1;
      } else {
        long missedDays = gap - 1;
        if (nextFreezes >= missedDays) {
          nextFreezes -= (int) missedDays;
          nextStreak = current.currentStreak() + 1;
        } else {
          nextStreak = 1;
        }
      }

      int nextLongest = Math.max(current.longestStreak(), nextStreak);
      return new StreakTransition(
          new StreakState(nextStreak, nextLongest, nextFreezes, todayLocal),
          true);
    }

    int nextLongest = Math.max(current.longestStreak(), 1);
    return new StreakTransition(
        new StreakState(1, nextLongest, current.streakFreezes(), todayLocal),
        true);
  }
}
