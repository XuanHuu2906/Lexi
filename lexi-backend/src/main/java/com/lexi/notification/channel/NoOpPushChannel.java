package com.lexi.notification.channel;

import com.lexi.notification.domain.PushSubscription;
import org.springframework.stereotype.Component;

/**
 * Default no-op Web Push channel when VAPID transport is not wired.
 * Real Web Push adapters can replace this bean cleanly.
 */
@Component
public class NoOpPushChannel implements PushChannel {

  @Override
  public DeliveryOutcome send(PushSubscription subscription, String title, String body, String url) {
    return DeliveryOutcome.SKIPPED;
  }
}
