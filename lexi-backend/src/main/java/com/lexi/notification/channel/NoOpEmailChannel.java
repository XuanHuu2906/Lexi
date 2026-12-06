package com.lexi.notification.channel;

import org.springframework.stereotype.Component;

@Component
public class NoOpEmailChannel implements EmailChannel {

  @Override
  public DeliveryOutcome send(String toEmail, String subject, String htmlBody) {
    return DeliveryOutcome.SKIPPED;
  }
}
