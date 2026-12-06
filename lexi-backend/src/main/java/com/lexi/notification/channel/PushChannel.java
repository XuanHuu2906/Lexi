package com.lexi.notification.channel;

import com.lexi.notification.domain.PushSubscription;

public interface PushChannel {

  enum DeliveryOutcome {
    SENT,
    SKIPPED,
    DEAD_SUBSCRIPTION,
    FAILED
  }

  DeliveryOutcome send(PushSubscription subscription, String title, String body, String url);
}
