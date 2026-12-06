package com.lexi.progress.service;

import com.lexi.common.error.BadRequestException;
import com.lexi.progress.dto.StatsOverviewResponse;
import com.lexi.progress.dto.StatsWeaknessResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SQL-aggregated learning statistics (UC16).
 */
@Service
public class StatsService {

  private static final Set<String> VALID_PERIODS = Set.of("all", "week", "month");

  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public StatsService(JdbcTemplate jdbcTemplate, Clock clock) {
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public StatsOverviewResponse overview(String userId, String rawPeriod) {
    String period = (rawPeriod == null || rawPeriod.isBlank()) ? "all" : rawPeriod.trim().toLowerCase();
    if (!VALID_PERIODS.contains(period)) {
      throw new BadRequestException("period must be one of: all, week, month");
    }

    LocalDateTime sinceUtc = periodStartUtc(period);

    Map<String, Integer> statusCounts = new HashMap<>();
    jdbcTemplate.query(
        """
            SELECT status::text AS status, COUNT(*) AS cnt
            FROM words
            WHERE "userId" = ?
            GROUP BY status
            """,
        rs -> {
          statusCounts.put(rs.getString("status"), rs.getInt("cnt"));
        },
        userId);

    int newCount = statusCounts.getOrDefault("NEW", 0);
    int learningCount = statusCounts.getOrDefault("LEARNING", 0);
    int masteredCount = statusCounts.getOrDefault("MASTERED", 0);
    int totalWords = newCount + learningCount + masteredCount;

    record ReviewAgg(int total, int correct, int activeDays) {}
    ReviewAgg reviewAgg;
    if (sinceUtc != null) {
      reviewAgg = jdbcTemplate.queryForObject(
          """
              SELECT
                COUNT(*) AS total,
                COALESCE(SUM(CASE WHEN quality >= 3 THEN 1 ELSE 0 END), 0) AS correct,
                COUNT(DISTINCT DATE("reviewedAt")) AS active_days
              FROM review_logs
              WHERE "userId" = ?
                AND "reviewedAt" >= ?
              """,
          (rs, rowNum) -> new ReviewAgg(
              rs.getInt("total"),
              rs.getInt("correct"),
              rs.getInt("active_days")),
          userId,
          Timestamp.valueOf(sinceUtc));
    } else {
      reviewAgg = jdbcTemplate.queryForObject(
          """
              SELECT
                COUNT(*) AS total,
                COALESCE(SUM(CASE WHEN quality >= 3 THEN 1 ELSE 0 END), 0) AS correct,
                COUNT(DISTINCT DATE("reviewedAt")) AS active_days
              FROM review_logs
              WHERE "userId" = ?
              """,
          (rs, rowNum) -> new ReviewAgg(
              rs.getInt("total"),
              rs.getInt("correct"),
              rs.getInt("active_days")),
          userId);
    }

    int reviewsCount = reviewAgg != null ? reviewAgg.total() : 0;
    int retentionRate = reviewsCount > 0
        ? (int) Math.round(((double) reviewAgg.correct() / reviewsCount) * 100.0)
        : 0;
    int activeDays = reviewAgg != null ? reviewAgg.activeDays() : 0;

    StatsOverviewResponse.QuizStats quizStats;
    if (sinceUtc != null) {
      quizStats = jdbcTemplate.queryForObject(
          """
              SELECT
                COUNT(*) AS cnt,
                COALESCE(AVG(CASE WHEN total > 0 THEN (score::double precision / total) ELSE 0 END), 0) AS avg_ratio
              FROM quiz_results
              WHERE "userId" = ?
                AND status = 'COMPLETED'
                AND "completedAt" >= ?
              """,
          (rs, rowNum) -> {
            int cnt = rs.getInt("cnt");
            int avgPct = cnt > 0 ? (int) Math.round(rs.getDouble("avg_ratio") * 100.0) : 0;
            return new StatsOverviewResponse.QuizStats(cnt, avgPct);
          },
          userId,
          Timestamp.valueOf(sinceUtc));
    } else {
      quizStats = jdbcTemplate.queryForObject(
          """
              SELECT
                COUNT(*) AS cnt,
                COALESCE(AVG(CASE WHEN total > 0 THEN (score::double precision / total) ELSE 0 END), 0) AS avg_ratio
              FROM quiz_results
              WHERE "userId" = ?
                AND status = 'COMPLETED'
              """,
          (rs, rowNum) -> {
            int cnt = rs.getInt("cnt");
            int avgPct = cnt > 0 ? (int) Math.round(rs.getDouble("avg_ratio") * 100.0) : 0;
            return new StatsOverviewResponse.QuizStats(cnt, avgPct);
          },
          userId);
    }

    return new StatsOverviewResponse(
        period,
        totalWords,
        masteredCount,
        learningCount,
        newCount,
        retentionRate,
        reviewsCount,
        activeDays,
        quizStats != null ? quizStats : new StatsOverviewResponse.QuizStats(0, 0));
  }

  @Transactional(readOnly = true)
  public StatsWeaknessResponse weakness(String userId) {
    List<StatsWeaknessResponse.WeakTopic> weakTopics = jdbcTemplate.query(
        """
            WITH recent AS (
              SELECT rl.quality, COALESCE(w.topic, 'Uncategorised') AS topic
              FROM review_logs rl
              JOIN words w ON w.id = rl."wordId"
              WHERE rl."userId" = ?
              ORDER BY rl."reviewedAt" DESC
              LIMIT 1000
            )
            SELECT
              topic,
              COUNT(*) AS reviews,
              ROUND((SUM(CASE WHEN quality >= 3 THEN 1 ELSE 0 END)::numeric / COUNT(*)) * 100)::int AS accuracy
            FROM recent
            GROUP BY topic
            ORDER BY accuracy ASC, reviews DESC, topic ASC
            LIMIT 10
            """,
        (rs, rowNum) -> new StatsWeaknessResponse.WeakTopic(
            rs.getString("topic"),
            rs.getInt("reviews"),
            rs.getInt("accuracy")),
        userId);

    List<StatsWeaknessResponse.WeakWord> weakWords = jdbcTemplate.query(
        """
            WITH recent AS (
              SELECT rl.quality, w.term, w.meaning
              FROM review_logs rl
              JOIN words w ON w.id = rl."wordId"
              WHERE rl."userId" = ?
              ORDER BY rl."reviewedAt" DESC
              LIMIT 1000
            )
            SELECT
              term,
              MAX(meaning) AS meaning,
              COUNT(*) AS fails
            FROM recent
            WHERE quality < 3
            GROUP BY term
            ORDER BY fails DESC, term ASC
            LIMIT 10
            """,
        (rs, rowNum) -> new StatsWeaknessResponse.WeakWord(
            rs.getString("term"),
            rs.getString("meaning"),
            rs.getInt("fails")),
        userId);

    return new StatsWeaknessResponse(weakTopics, weakWords);
  }

  private LocalDateTime periodStartUtc(String period) {
    Instant now = clock.instant();
    if ("week".equals(period)) {
      return LocalDateTime.ofInstant(now.minus(7, ChronoUnit.DAYS), ZoneOffset.UTC);
    }
    if ("month".equals(period)) {
      return LocalDateTime.ofInstant(now.minus(30, ChronoUnit.DAYS), ZoneOffset.UTC);
    }
    return null;
  }
}
