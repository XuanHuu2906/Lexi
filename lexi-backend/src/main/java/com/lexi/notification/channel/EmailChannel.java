package com.lexi.notification.channel;

public interface EmailChannel {

  enum DeliveryOutcome {
    SENT,
    SKIPPED,
    FAILED
  }

  DeliveryOutcome send(String toEmail, String subject, String htmlBody);
}
