package com.lexi.notification.service;

import com.lexi.config.NotificationProperties;
import com.lexi.notification.channel.EmailChannel;
import com.lexi.notification.channel.PushChannel;
import com.lexi.notification.domain.Notification;
import com.lexi.notification.domain.NotificationType;
import com.lexi.notification.domain.PushSubscription;
import com.lexi.notification.repository.NotificationRepository;
import com.lexi.notification.repository.PushSubscriptionRepository;
import com.lexi.notification.repository.ReminderDeliveryRepository;
import com.lexi.progress.domain.Streak;
import com.lexi.progress.repository.StreakRepository;
import com.lexi.users.domain.Setting;
import com.lexi.users.domain.User;
import com.lexi.users.repository.SettingRepository;
import com.lexi.users.repository.UserRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Coordinates due reminder discovery, atomic idempotency claiming, opt-out &
 * account-state re-checks, multi-channel delivery, dead push cleanup, and
 * per-channel outcome tracking.
 */
@Service
public class ReminderDispatcherService {

  public static final String DAILY_REMINDER_TYPE = "DAILY_REMINDER";
  private static final Logger log = LoggerFactory.getLogger(ReminderDispatcherService.class);

  private final JdbcTemplate jdbcTemplate;
  private final UserRepository userRepository;
  private final SettingRepository settingRepository;
  private final StreakRepository streakRepository;
  private final NotificationRepository notificationRepository;
  private final PushSubscriptionRepository pushSubscriptionRepository;
  private final ReminderDeliveryRepository deliveryRepository;
  private final PushChannel pushChannel;
  private final EmailChannel emailChannel;
  private final NotificationProperties properties;
  private final TransactionTemplate txTemplate;

  public ReminderDispatcherService(
      JdbcTemplate jdbcTemplate,
      UserRepository userRepository,
      SettingRepository settingRepository,
      StreakRepository streakRepository,
      NotificationRepository notificationRepository,
      PushSubscriptionRepository pushSubscriptionRepository,
      ReminderDeliveryRepository deliveryRepository,
      PushChannel pushChannel,
      EmailChannel emailChannel,
      NotificationProperties properties,
      PlatformTransactionManager transactionManager) {
    this.jdbcTemplate = jdbcTemplate;
    this.userRepository = userRepository;
    this.settingRepository = settingRepository;
    this.streakRepository = streakRepository;
    this.notificationRepository = notificationRepository;
    this.pushSubscriptionRepository = pushSubscriptionRepository;
    this.deliveryRepository = deliveryRepository;
    this.pushChannel = pushChannel;
    this.emailChannel = emailChannel;
    this.properties = properties;
    this.txTemplate = new TransactionTemplate(transactionManager);
  }

  public record DueCandidate(String userId, String reminderTime, String timeZone) {}

  public int sweepDueReminders(Instant now) {
    List<DueCandidate> candidates = jdbcTemplate.query(
        """
            SELECT s."userId", s."reminderTime", s."timeZone"
            FROM settings s
            JOIN users u ON u.id = s."userId"
            WHERE s."notifyEnabled" = true
              AND u."disabledAt" IS NULL
            """,
        (rs, rowNum) -> new DueCandidate(
            rs.getString("userId"),
            rs.getString("reminderTime"),
            rs.getString("timeZone")));

    int delivered = 0;
    for (DueCandidate c : candidates) {
      Optional<LocalDate> dueDate = ReminderWindowEvaluator.dueLocalDate(
          now,
          c.reminderTime(),
          c.timeZone(),
          properties.backfillWindowMinutes());
      if (dueDate.isPresent()) {
        try {
          if (deliverReminder(c.userId(), dueDate.get(), now)) {
            delivered++;
          }
        } catch (Exception ex) {
          log.warn("Failed to deliver reminder for userId={}: {}", c.userId(), ex.getMessage());
        }
      }
    }
    return delivered;
  }

  public boolean deliverReminder(String userId, LocalDate localDate, Instant now) {
    LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

    record ClaimedContext(
        String deliveryId,
        String notificationId,
        String email,
        String content,
        List<PushSubscription> subscriptions
    ) {}

    // Short Tx 1: re-verify opt-out & disabled account, atomically claim idempotency key,
    // create in-app notification, and read push subscriptions.
    ClaimedContext claimed = txTemplate.execute(status -> {
      Optional<User> userOpt = userRepository.findById(userId);
      if (userOpt.isEmpty() || userOpt.get().getDisabledAt() != null) {
        return null;
      }

      Optional<Setting> settingOpt = settingRepository.findByUser_Id(userId);
      if (settingOpt.isEmpty() || !settingOpt.get().isNotifyEnabled()) {
        return null;
      }

      Optional<String> deliveryIdOpt = deliveryRepository.claimDelivery(
          userId,
          localDate,
          DAILY_REMINDER_TYPE,
          nowUtc);
      if (deliveryIdOpt.isEmpty()) {
        return null; // Already claimed by another instance or retry
      }

      int dueWords = countDueWords(userId, nowUtc);
      Optional<Streak> streakOpt = streakRepository.findByUser_Id(userId);
      boolean activeToday = streakOpt
          .map(Streak::getLastActiveDate)
          .map(LocalDateTime::toLocalDate)
          .map(d -> !d.isBefore(localDate))
          .orElse(false);
      int currentStreak = streakOpt.map(Streak::getCurrentStreak).orElse(0);

      String content;
      NotificationType type;
      if (dueWords > 0) {
        content = "Bạn có " + dueWords + " từ cần ôn hôm nay. Học một chút nhé!";
        type = NotificationType.REVIEW_DUE;
      } else if (currentStreak > 0 && !activeToday) {
        content = "Đừng để mất chuỗi " + currentStreak + " ngày! Ôn tập ngay để giữ streak.";
        type = NotificationType.STREAK_RISK;
      } else {
        content = "Dành vài phút học tiếng Anh hôm nay nhé!";
        type = NotificationType.ENCOURAGEMENT;
      }

      Notification notif = notificationRepository.save(new Notification(
          CUID.randomCUID1().toString(),
          userOpt.get(),
          content,
          type,
          nowUtc));

      List<PushSubscription> subs = pushSubscriptionRepository.findAllByUser_Id(userId);
      return new ClaimedContext(
          deliveryIdOpt.get(),
          notif.getId(),
          userOpt.get().getEmail(),
          content,
          subs);
    });

    if (claimed == null) {
      return false;
    }

    // Outside Tx: dispatch external push & email channels
    String pushStatus = dispatchPush(claimed.subscriptions(), claimed.content());
    String emailStatus = dispatchEmail(claimed.email(), claimed.content());

    // Short Tx 2: persist per-channel delivery outcomes
    txTemplate.executeWithoutResult(status ->
        deliveryRepository.recordOutcome(
            claimed.deliveryId(),
            claimed.notificationId(),
            pushStatus,
            emailStatus,
            nowUtc));

    return true;
  }

  private String dispatchPush(List<PushSubscription> subscriptions, String content) {
    if (subscriptions.isEmpty()) {
      return "SKIPPED";
    }
    int sent = 0;
    int failed = 0;
    for (PushSubscription sub : subscriptions) {
      PushChannel.DeliveryOutcome outcome = pushChannel.send(sub, "Lexi", content, "/review");
      if (outcome == PushChannel.DeliveryOutcome.SENT) {
        sent++;
      } else if (outcome == PushChannel.DeliveryOutcome.DEAD_SUBSCRIPTION) {
        txTemplate.executeWithoutResult(status ->
            pushSubscriptionRepository.deleteByEndpoint(sub.getEndpoint()));
      } else if (outcome == PushChannel.DeliveryOutcome.FAILED) {
        failed++;
      }
    }
    if (sent > 0) {
      return "SENT";
    }
    return failed > 0 ? "FAILED" : "SKIPPED";
  }

  private String dispatchEmail(String email, String content) {
    EmailChannel.DeliveryOutcome outcome = emailChannel.send(
        email,
        "Nhắc học Lexi",
        "<p>" + content + "</p><p><a href=\"https://lexi.app/review\">Vào ôn tập →</a></p>");
    return outcome.name();
  }

  private int countDueWords(String userId, LocalDateTime nowUtc) {
    Integer count = jdbcTemplate.queryForObject(
        """
            SELECT COUNT(*)
            FROM words w
            JOIN srs_data s ON s."wordId" = w.id
            WHERE w."userId" = ?
              AND s."nextReviewAt" <= ?
            """,
        Integer.class,
        userId,
        Timestamp.valueOf(nowUtc));
    return count != null ? count : 0;
  }
}
