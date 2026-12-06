package com.lexi.progress.service;

import com.lexi.progress.domain.Badge;
import com.lexi.progress.domain.Streak;
import com.lexi.progress.domain.UserBadge;
import com.lexi.progress.dto.BadgesResponse;
import com.lexi.progress.dto.StreakStatusResponse;
import com.lexi.progress.repository.BadgeRepository;
import com.lexi.progress.repository.StreakRepository;
import com.lexi.progress.repository.UserBadgeRepository;
import com.lexi.users.domain.Setting;
import com.lexi.users.repository.SettingRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class GamificationService {

  private static final int DEFAULT_DAILY_GOAL = 10;

  private final StreakRepository streakRepository;
  private final SettingRepository settingRepository;
  private final BadgeRepository badgeRepository;
  private final UserBadgeRepository userBadgeRepository;
  private final LearningActivityService learningActivityService;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public GamificationService(
      StreakRepository streakRepository,
      SettingRepository settingRepository,
      BadgeRepository badgeRepository,
      UserBadgeRepository userBadgeRepository,
      LearningActivityService learningActivityService,
      JdbcTemplate jdbcTemplate,
      Clock clock) {
    this.streakRepository = streakRepository;
    this.settingRepository = settingRepository;
    this.badgeRepository = badgeRepository;
    this.userBadgeRepository = userBadgeRepository;
    this.learningActivityService = learningActivityService;
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  /**
   * UC17 — strictly read-only streak view. Never mutates DB and never consumes
   * streak freezes on GET.
   */
  @Transactional(readOnly = true)
  public StreakStatusResponse getStreak(String userId) {
    Optional<Setting> settingOpt = settingRepository.findByUser_Id(userId);
    int dailyGoal = settingOpt.map(Setting::getDailyGoal).orElse(DEFAULT_DAILY_GOAL);
    ZoneId zone = StreakCalculator.resolveZone(
        settingOpt.map(Setting::getTimeZone).orElse(null));

    LocalDate todayLocal = StreakCalculator.localDateOf(clock.instant(), zone);
    LocalDateTime startOfTodayUtc = StreakCalculator.startOfLocalDayUtc(todayLocal, zone);

    int wordsToday = learningActivityService.countDistinctReviewedWordsSince(userId, startOfTodayUtc);
    boolean goalMet = wordsToday >= dailyGoal;

    Optional<Streak> streakOpt = streakRepository.findByUser_Id(userId);
    StreakCalculator.StreakState state = streakOpt
        .map(s -> new StreakCalculator.StreakState(
            s.getCurrentStreak(),
            s.getLongestStreak(),
            s.getStreakFreezes(),
            s.getLastActiveDate() != null ? s.getLastActiveDate().toLocalDate() : null))
        .orElse(new StreakCalculator.StreakState(0, 0, 0, null));

    StreakCalculator.ReadOnlyStreakView view = StreakCalculator.evaluateReadOnly(state, todayLocal);
    Instant lastActiveInstant = view.lastActiveLocalDate() != null
        ? view.lastActiveLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant()
        : null;

    return new StreakStatusResponse(
        view.effectiveCurrentStreak(),
        view.longestStreak(),
        view.streakFreezes(),
        lastActiveInstant,
        new StreakStatusResponse.TodayProgress(wordsToday, dailyGoal, goalMet));
  }

  /**
   * UC17 — evaluate and idempotently award any newly-met badges, then return
   * all catalogue badges with earned status.
   */
  @Transactional
  public BadgesResponse getBadges(String userId) {
    List<String> newlyEarned = evaluateAndAwardBadges(userId);

    List<Badge> allBadges = badgeRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt", "id"));
    Map<String, Instant> earnedAtByBadgeId = new HashMap<>();
    for (UserBadge ub : userBadgeRepository.findAllByUser_Id(userId)) {
      earnedAtByBadgeId.put(
          ub.getBadge().getId(),
          ub.getEarnedAt().toInstant(ZoneOffset.UTC));
    }

    List<BadgesResponse.BadgeItem> items = allBadges.stream()
        .map(b -> {
          Instant earnedAt = earnedAtByBadgeId.get(b.getId());
          return new BadgesResponse.BadgeItem(
              b.getCode(),
              b.getName(),
              b.getDescription(),
              b.getIcon(),
              earnedAt != null,
              earnedAt);
        })
        .toList();

    return new BadgesResponse(newlyEarned, items);
  }

  @Transactional
  public List<String> evaluateAndAwardBadges(String userId) {
    int wordCount = queryCount("SELECT COUNT(*) FROM words WHERE \"userId\" = ?", userId);
    int perfectQuizCount = queryCount(
        "SELECT COUNT(*) FROM quiz_results WHERE \"userId\" = ? AND status = 'COMPLETED' AND total > 0 AND score = total",
        userId);
    int completedConvCount = queryCount(
        "SELECT COUNT(*) FROM conversation_logs WHERE \"userId\" = ? AND status = 'COMPLETED'",
        userId);
    int longestStreak = streakRepository.findByUser_Id(userId)
        .map(Streak::getLongestStreak)
        .orElse(0);

    Map<String, Boolean> met = Map.of(
        "first_word", wordCount >= 1,
        "word_collector_50", wordCount >= 50,
        "streak_7", longestStreak >= 7,
        "streak_30", longestStreak >= 30,
        "quiz_perfect", perfectQuizCount >= 1,
        "first_conversation", completedConvCount >= 1);

    List<Badge> allBadges = badgeRepository.findAll();
    Set<String> alreadyEarnedIds = userBadgeRepository.findAllByUser_Id(userId)
        .stream()
        .map(ub -> ub.getBadge().getId())
        .collect(Collectors.toSet());

    LocalDateTime nowUtc = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    List<String> newlyEarnedCodes = new ArrayList<>();

    for (Badge badge : allBadges) {
      if (alreadyEarnedIds.contains(badge.getId())) {
        continue;
      }
      if (Boolean.TRUE.equals(met.get(badge.getCode()))) {
        int inserted = jdbcTemplate.update(
            """
                INSERT INTO user_badges (id, "userId", "badgeId", "earnedAt")
                VALUES (?, ?, ?, ?)
                ON CONFLICT ("userId", "badgeId") DO NOTHING
                """,
            CUID.randomCUID1().toString(),
            userId,
            badge.getId(),
            Timestamp.valueOf(nowUtc));
        if (inserted == 1) {
          newlyEarnedCodes.add(badge.getCode());
        }
      }
    }

    return newlyEarnedCodes;
  }

  private int queryCount(String sql, String userId) {
    Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId);
    return count != null ? count : 0;
  }
}
