package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.config.ServicesInMemoryConfig;
import com.arcadiaeditions.notifications.consumer.config.TestClock;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderConfirmationSent;
import com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory.NotificationRepositoryInMemory;
import com.arcadiaeditions.payments.processing.events.avro.PaymentCaptured;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * PaymentCaptured on payment-captured-event-v1 calls sendOrderConfirmation (C-12). In-memory service, no Kafka.
 */
class PaymentCapturedConsumerServiceTest {

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    PaymentCapturedConsumerService consumer =
            new PaymentCapturedConsumerService(context.notificationsConsumerService());

    NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    /**
     * C-12 first delivery: ORD-012 has no Notification (data.sql). PaymentCaptured carries orderId, customerId and
     * customerEmail (A-04). The sent outcome persists the notification and emits only OrderConfirmationSent.
     */
    @Test
    void paymentCapturedForOrd012SendsOrderConfirmation() {
        assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-012", NotificationType.ORDER_CONFIRMATION)
                .isEmpty());
        var payload = new PaymentCaptured("ORD-012", "CUST-012", "customer012@example.com", null, null, null, null);

        consumer.onPaymentCapturedEventV1(payload, null);

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-012", NotificationType.ORDER_CONFIRMATION)
                .orElseThrow();
        assertEquals("ORD-012", saved.getOrderId());
        assertEquals("CUST-012", saved.getCustomerId());
        assertEquals("customer012@example.com", saved.getRecipient());
        assertEquals(NotificationType.ORDER_CONFIRMATION, saved.getType());
        assertEquals(NotificationChannel.EMAIL, saved.getChannel());
        assertEquals(NotificationStatus.SENT, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getCreatedAt());
        assertEquals(TestClock.NOW, saved.getSentAt());
        assertNull(saved.getFailedAt());
        assertNull(saved.getFailureReason());

        var requests = context.getNotificationDeliveryStub().requests();
        assertEquals(1, requests.size());
        assertEquals("customer012@example.com", requests.get(0).recipient());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(1, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (OrderConfirmationSent)
                producer.getOnOrderConfirmationSentCapturedMessages().get(0).getPayload();
        assertEquals(saved.getNotificationId(), event.getNotificationId());
        assertEquals("ORD-012", event.getOrderId());
        assertEquals("CUST-012", event.getCustomerId());
        assertEquals("customer012@example.com", event.getRecipient());
    }
}
