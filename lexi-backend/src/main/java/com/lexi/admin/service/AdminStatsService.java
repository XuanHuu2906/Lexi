package com.lexi.admin.service;

import com.lexi.admin.dto.AdminOverviewResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Service
public class AdminStatsService {

  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public AdminStatsService(JdbcTemplate jdbcTemplate, Clock clock) {
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public AdminOverviewResponse overview() {
    LocalDateTime since = LocalDateTime.ofInstant(
        clock.instant().minus(7, ChronoUnit.DAYS),
        ZoneOffset.UTC);

    long totalUsers = queryLong("SELECT COUNT(*) FROM users");
    long activeUsers = queryLong(
        "SELECT COUNT(*) FROM users WHERE \"lastActiveAt\" >= ?",
        Timestamp.valueOf(since));
    long totalWords = queryLong("SELECT COUNT(*) FROM toeic_words");
    long totalScenarios = queryLong("SELECT COUNT(*) FROM conversation_scenarios");
    long lockedUsers = queryLong("SELECT COUNT(*) FROM users WHERE \"disabledAt\" IS NOT NULL");

    return new AdminOverviewResponse(
        totalUsers,
        activeUsers,
        totalWords,
        totalScenarios,
        lockedUsers);
  }

  private long queryLong(String sql, Object... args) {
    Long val = jdbcTemplate.queryForObject(sql, Long.class, args);
    return val != null ? val : 0L;
  }
}
