package com.lexi.progress.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class StreakCalculatorTest {

  @Test
  void shouldRespectUserTimezoneAcrossMidnight() {
    ZoneId hanoi = StreakCalculator.resolveZone("Asia/Ho_Chi_Minh"); // UTC+7
    // 2026-12-06T17:30:00Z is already 2026-12-07 00:30 in Asia/Ho_Chi_Minh
    Instant afterLocalMidnight = Instant.parse("2026-12-06T17:30:00Z");

    LocalDate localDate = StreakCalculator.localDateOf(afterLocalMidnight, hanoi);
    assertThat(localDate).isEqualTo(LocalDate.of(2026, 12, 7));

    LocalDateTime startUtc = StreakCalculator.startOfLocalDayUtc(localDate, hanoi);
    assertThat(startUtc).isEqualTo(LocalDateTime.of(2026, 12, 6, 17, 0));
  }

  @Test
  void shouldHandleDstTransitionCleanly() {
    ZoneId newYork = StreakCalculator.resolveZone("America/New_York");
    // 2026-03-08 is US spring-forward DST date (02:00 -> 03:00, UTC-5 -> UTC-4)
    LocalDate dstDate = LocalDate.of(2026, 3, 8);
    LocalDate nextDate = LocalDate.of(2026, 3, 9);

    assertThat(StreakCalculator.startOfLocalDayUtc(dstDate, newYork))
        .isEqualTo(LocalDateTime.of(2026, 3, 8, 5, 0));
    assertThat(StreakCalculator.startOfLocalDayUtc(nextDate, newYork))
        .isEqualTo(LocalDateTime.of(2026, 3, 9, 4, 0));
  }

  @Test
  void shouldNotDoubleIncrementOnSameDayOrBackwardTimezoneShift() {
    var state = new StreakCalculator.StreakState(5, 5, 1, LocalDate.of(2026, 12, 6));

    // Same local date
    var sameDay = StreakCalculator.applyGoalMet(state, LocalDate.of(2026, 12, 6));
    assertThat(sameDay.changed()).isFalse();
    assertThat(sameDay.nextState().currentStreak()).isEqualTo(5);

    // User flies west (timezone shifts local date back to Dec 5)
    var backward = StreakCalculator.applyGoalMet(state, LocalDate.of(2026, 12, 5));
    assertThat(backward.changed()).isFalse();
    assertThat(backward.nextState().currentStreak()).isEqualTo(5);
  }

  @Test
  void shouldConsumeFreezeOnceForMissedDayAndNeverAgainOnRepeat() {
    var state = new StreakCalculator.StreakState(4, 4, 2, LocalDate.of(2026, 12, 1));

    // Missed Dec 2 (1 day missed), completes goal on Dec 3 -> consumes 1 freeze, streak becomes 5
    var afterMiss = StreakCalculator.applyGoalMet(state, LocalDate.of(2026, 12, 3));
    assertThat(afterMiss.changed()).isTrue();
    assertThat(afterMiss.nextState().currentStreak()).isEqualTo(5);
    assertThat(afterMiss.nextState().longestStreak()).isEqualTo(5);
    assertThat(afterMiss.nextState().streakFreezes()).isEqualTo(1);
    assertThat(afterMiss.nextState().lastActiveLocalDate()).isEqualTo(LocalDate.of(2026, 12, 3));

    // Repeated activity on Dec 3 does NOT consume another freeze or double increment
    var repeat = StreakCalculator.applyGoalMet(afterMiss.nextState(), LocalDate.of(2026, 12, 3));
    assertThat(repeat.changed()).isFalse();
    assertThat(repeat.nextState().streakFreezes()).isEqualTo(1);
    assertThat(repeat.nextState().currentStreak()).isEqualTo(5);
  }

  @Test
  void shouldResetStreakWhenInsufficientFreezesAndKeepReadOnlyPure() {
    var state = new StreakCalculator.StreakState(7, 10, 1, LocalDate.of(2026, 12, 1));

    // On Dec 3 (1 missed day, 1 freeze available): read-only view keeps streak=7 and freezes=1 untouched
    var viewProtected = StreakCalculator.evaluateReadOnly(state, LocalDate.of(2026, 12, 3));
    assertThat(viewProtected.effectiveCurrentStreak()).isEqualTo(7);
    assertThat(viewProtected.streakFreezes()).isEqualTo(1);

    // On Dec 4 (2 missed days, only 1 freeze): read-only view shows 0, freezes still untouched
    var viewBroken = StreakCalculator.evaluateReadOnly(state, LocalDate.of(2026, 12, 4));
    assertThat(viewBroken.effectiveCurrentStreak()).isEqualTo(0);
    assertThat(viewBroken.streakFreezes()).isEqualTo(1);

    // Completing goal on Dec 4 resets streak to 1 without wasting the insufficient freeze
    var reset = StreakCalculator.applyGoalMet(state, LocalDate.of(2026, 12, 4));
    assertThat(reset.nextState().currentStreak()).isEqualTo(1);
    assertThat(reset.nextState().longestStreak()).isEqualTo(10);
    assertThat(reset.nextState().streakFreezes()).isEqualTo(1);
  }
}
