package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.config.ServicesInMemoryConfig;
import com.arcadiaeditions.notifications.consumer.config.TestClock;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderCancelledNotificationSent;
import com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory.NotificationRepositoryInMemory;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCancelled;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * OrderCancelled on order-cancelled-event-v1 calls sendOrderCancelledNotification (C-03, C-33). In-memory service, no
 * Kafka.
 */
class OrderCancelledConsumerServiceTest {

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    OrderCancelledConsumerService consumer = new OrderCancelledConsumerService(context.notificationsConsumerService());

    NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    private static OrderCancelled cancelled(String n, String reason) {
        return new OrderCancelled(
                "ORD-" + n, 1, "CUST-" + n, "customer" + n + "@example.com", reason, "2026-10-14T10:00:00Z");
    }

    /** C-03 first delivery: ORD-003 has no Notification (data.sql), reason PAYMENT_DECLINED. */
    @Test
    void orderCancelledForOrd003SendsNotification() {
        assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-003", NotificationType.ORDER_CANCELLED)
                .isEmpty());

        consumer.onOrderCancelledEventV1(cancelled("003", "PAYMENT_DECLINED"), null);

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-003", NotificationType.ORDER_CANCELLED)
                .orElseThrow();
        assertEquals("CUST-003", saved.getCustomerId());
        assertEquals("customer003@example.com", saved.getRecipient());
        assertEquals(NotificationChannel.EMAIL, saved.getChannel());
        assertEquals(NotificationStatus.SENT, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getSentAt());
        assertNull(saved.getFailedAt());
        assertEquals("Your order ORD-003 was cancelled: PAYMENT_DECLINED. No payment was captured.", saved.getBody());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                1,
                producer.getOnOrderCancelledNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (OrderCancelledNotificationSent) producer.getOnOrderCancelledNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(saved.getNotificationId(), event.getNotificationId());
        assertEquals("PAYMENT_DECLINED", String.valueOf(event.getReason()));
    }

    /** C-33: reason PAYMENT_VOID_FAILED reaches the service by name; the body warns about the hold. */
    @Test
    void orderCancelledWithVoidFailedReasonSaysHoldMayShow() {
        consumer.onOrderCancelledEventV1(cancelled("033", "PAYMENT_VOID_FAILED"), null);

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-033", NotificationType.ORDER_CANCELLED)
                .orElseThrow();
        assertEquals(NotificationStatus.SENT, saved.getStatus());
        assertEquals(
                "Your order ORD-033 was cancelled: PAYMENT_VOID_FAILED. No payment was captured, but the hold may"
                        + " still show on your statement until it is released.",
                saved.getBody());
    }
}
