package com.arcadiaeditions.notifications.consumer.core.outbound;

import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;

/**
 * Outbound port: delivers a notification to a customer. Answers sent, or failed with a reason.
 */
public interface NotificationDelivery {

    DeliveryResult deliver(DeliveryRequest request);

    /** What a delivery needs. */
    record DeliveryRequest(NotificationChannel channel, String recipient, String subject, String body) {}

    /** Answer of a delivery: sent, or failed with a reason (for example {@code mailbox_unavailable}). */
    record DeliveryResult(boolean sent, String failureReason) {

        public static DeliveryResult ofSent() {
            return new DeliveryResult(true, null);
        }

        public static DeliveryResult ofFailed(String reason) {
            return new DeliveryResult(false, reason);
        }
    }
}
