package com.lexi.notification.repository;

import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Persistent idempotency & per-channel outcome store for daily reminders.
 * Uses PostgreSQL's UNIQUE ("userId", "localDate", "reminderType") constraint
 * so multi-instance schedulers and retries never send duplicate notifications.
 */
@Repository
public class ReminderDeliveryRepository {

  private final JdbcTemplate jdbcTemplate;

  public ReminderDeliveryRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public Optional<String> claimDelivery(
      String userId,
      LocalDate localDate,
      String reminderType,
      LocalDateTime nowUtc) {
    String id = CUID.randomCUID1().toString();
    int inserted = jdbcTemplate.update(
        """
            INSERT INTO reminder_deliveries (
              id, "userId", "localDate", "reminderType",
              "pushStatus", "emailStatus", attempts, "createdAt", "updatedAt"
            )
            VALUES (?, ?, ?, ?, 'PENDING', 'PENDING', 1, ?, ?)
            ON CONFLICT ("userId", "localDate", "reminderType") DO NOTHING
            """,
        id,
        userId,
        Date.valueOf(localDate),
        reminderType,
        Timestamp.valueOf(nowUtc),
        Timestamp.valueOf(nowUtc));

    return inserted == 1 ? Optional.of(id) : Optional.empty();
  }

  public void recordOutcome(
      String deliveryId,
      String inAppNotificationId,
      String pushStatus,
      String emailStatus,
      LocalDateTime nowUtc) {
    jdbcTemplate.update(
        """
            UPDATE reminder_deliveries
            SET "inAppNotificationId" = ?,
                "pushStatus" = ?,
                "emailStatus" = ?,
                "updatedAt" = ?
            WHERE id = ?
            """,
        inAppNotificationId,
        pushStatus,
        emailStatus,
        Timestamp.valueOf(nowUtc),
        deliveryId);
  }
}
