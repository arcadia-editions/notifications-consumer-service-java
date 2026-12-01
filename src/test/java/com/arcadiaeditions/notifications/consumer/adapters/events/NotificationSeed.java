package com.arcadiaeditions.notifications.consumer.adapters.events;

import com.arcadiaeditions.notifications.consumer.core.domain.Notification;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Per-test data of the Kafka integration tests. Every Spring context drops and recreates the schema and reloads
 * data.sql (application-test.yml), and the contexts share one PostgreSQL, so a test must not rely on rows of data.sql
 * that another context, or another process on the same stack, may have wiped: it gets a fresh order id and writes the
 * rows its precondition needs, shaped like the data.sql chain it stands for (C-01 and C-13: a SENT notification).
 */
final class NotificationSeed {

    private NotificationSeed() {}

    /** A fresh order id, so no earlier run or context has a row for it. */
    static String freshOrderId() {
        return "ORD-IT-" + UUID.randomUUID();
    }

    /** Stands for C-01 (type ORDER_CONFIRMATION) or C-13 (type STOCK_UNAVAILABLE, with skus): SENT, EMAIL. */
    static Notification sent(
            NotificationRepository repository,
            String orderId,
            String customerId,
            String recipient,
            NotificationType type,
            List<String> skus) {
        Instant now = Instant.now();
        return repository.save(new Notification()
                .setNotificationId("NTF-IT-" + UUID.randomUUID())
                .setCustomerId(customerId)
                .setOrderId(orderId)
                .setSkus(skus)
                .setType(type)
                .setChannel(NotificationChannel.EMAIL)
                .setStatus(NotificationStatus.SENT)
                .setSubject("seed " + orderId)
                .setBody("seed " + orderId)
                .setRecipient(recipient)
                .setCreatedAt(now.minusSeconds(10))
                .setSentAt(now));
    }
}
