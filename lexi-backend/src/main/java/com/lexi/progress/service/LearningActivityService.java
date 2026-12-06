package com.lexi.progress.service;

import com.lexi.progress.domain.Streak;
import com.lexi.progress.repository.StreakRepository;
import com.lexi.users.domain.Setting;
import com.lexi.users.domain.User;
import com.lexi.users.repository.SettingRepository;
import com.lexi.users.repository.UserRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Activity-driven streak updater invoked when a learning event (such as a review)
 * completes. Uses the user's configured {@code Setting.timeZone} and locks the
 * user's {@code Streak} row so concurrent reviews never double-increment.
 */
@Service
public class LearningActivityService {

  private static final int DEFAULT_DAILY_GOAL = 10;

  private final SettingRepository settingRepository;
  private final StreakRepository streakRepository;
  private final UserRepository userRepository;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public LearningActivityService(
      SettingRepository settingRepository,
      StreakRepository streakRepository,
      UserRepository userRepository,
      JdbcTemplate jdbcTemplate,
      Clock clock) {
    this.settingRepository = settingRepository;
    this.streakRepository = streakRepository;
    this.userRepository = userRepository;
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  @Transactional
  public void onReviewCompleted(String userId) {
    Optional<Setting> settingOpt = settingRepository.findByUser_Id(userId);
    int dailyGoal = settingOpt.map(Setting::getDailyGoal).orElse(DEFAULT_DAILY_GOAL);
    ZoneId zone = StreakCalculator.resolveZone(
        settingOpt.map(Setting::getTimeZone).orElse(null));

    LocalDate todayLocal = StreakCalculator.localDateOf(clock.instant(), zone);
    LocalDateTime startOfTodayUtc = StreakCalculator.startOfLocalDayUtc(todayLocal, zone);

    int wordsToday = countDistinctReviewedWordsSince(userId, startOfTodayUtc);
    if (wordsToday < dailyGoal) {
      return;
    }

    Streak streak = streakRepository.findByUser_IdForUpdate(userId)
        .orElseGet(() -> createStreakIfUserExists(userId));
    if (streak == null) {
      return;
    }

    LocalDate lastLocal = streak.getLastActiveDate() != null
        ? streak.getLastActiveDate().toLocalDate()
        : null;

    StreakCalculator.StreakState current = new StreakCalculator.StreakState(
        streak.getCurrentStreak(),
        streak.getLongestStreak(),
        streak.getStreakFreezes(),
        lastLocal);

    StreakCalculator.StreakTransition transition = StreakCalculator.applyGoalMet(current, todayLocal);
    if (transition.changed()) {
      StreakCalculator.StreakState next = transition.nextState();
      streak.applyUpdate(
          next.currentStreak(),
          next.longestStreak(),
          next.streakFreezes(),
          next.lastActiveLocalDate().atStartOfDay());
    }
  }

  public int countDistinctReviewedWordsSince(String userId, LocalDateTime startUtc) {
    Integer count = jdbcTemplate.queryForObject(
        """
            SELECT COUNT(DISTINCT "wordId")
            FROM review_logs
            WHERE "userId" = ?
              AND "reviewedAt" >= ?
            """,
        Integer.class,
        userId,
        Timestamp.valueOf(startUtc));
    return count != null ? count : 0;
  }

  private Streak createStreakIfUserExists(String userId) {
    Optional<User> user = userRepository.findById(userId);
    if (user.isEmpty()) {
      return null;
    }
    return streakRepository.saveAndFlush(new Streak(CUID.randomCUID1().toString(), user.get()));
  }
}
