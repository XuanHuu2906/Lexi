package com.lexi.notification.scheduler;

import com.lexi.notification.service.ReminderDispatcherService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;

/**
 * Automatic reminder scheduler, disabled cleanly when
 * {@code lexi.notifications.reminders-enabled=false} (default in test/dev).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "lexi.notifications.reminders-enabled", havingValue = "true")
public class ReminderScheduler {

  private final ReminderDispatcherService dispatcher;
  private final Clock clock;

  public ReminderScheduler(ReminderDispatcherService dispatcher, Clock clock) {
    this.dispatcher = dispatcher;
    this.clock = clock;
  }

  @Scheduled(cron = "0 * * * * *")
  public void runMinuteSweep() {
    dispatcher.sweepDueReminders(clock.instant());
  }
}
