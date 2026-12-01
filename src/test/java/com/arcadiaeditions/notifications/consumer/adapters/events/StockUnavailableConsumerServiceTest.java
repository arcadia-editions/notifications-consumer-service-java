package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.config.ServicesInMemoryConfig;
import com.arcadiaeditions.notifications.consumer.config.TestClock;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.events.avro.StockUnavailableNotificationSent;
import com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory.NotificationRepositoryInMemory;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailable;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailableItem;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * StockUnavailable on stock-unavailable-event-v1 calls sendStockUnavailableNotification (C-14, C-30). In-memory
 * service, no Kafka.
 */
class StockUnavailableConsumerServiceTest {

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    StockUnavailableConsumerService consumer =
            new StockUnavailableConsumerService(context.notificationsConsumerService());

    NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    /** C-14 first delivery: ORD-014 has no Notification (data.sql); one unavailable item SKU-005. */
    @Test
    void stockUnavailableForOrd014SendsNotification() {
        assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-014", NotificationType.STOCK_UNAVAILABLE)
                .isEmpty());
        var payload = new StockUnavailable(
                "ORD-014", "CUST-014", "customer014@example.com", List.of(new StockUnavailableItem("SKU-005", 3, 1)));

        consumer.onStockUnavailableEventV1(payload, null);

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-014", NotificationType.STOCK_UNAVAILABLE)
                .orElseThrow();
        assertEquals("CUST-014", saved.getCustomerId());
        assertEquals("customer014@example.com", saved.getRecipient());
        assertEquals(List.of("SKU-005"), saved.getSkus());
        assertEquals(NotificationChannel.EMAIL, saved.getChannel());
        assertEquals(NotificationStatus.SENT, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getSentAt());
        assertNull(saved.getFailedAt());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                1,
                producer.getOnStockUnavailableNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (StockUnavailableNotificationSent) producer.getOnStockUnavailableNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(saved.getNotificationId(), event.getNotificationId());
        assertEquals("ORD-014", event.getOrderId());
    }

    /** Two items (C-30 SKUs) under a fresh orderId: every item's sku reaches the notification. */
    @Test
    void stockUnavailableWithTwoItemsKeepsBothSkus() {
        var payload = new StockUnavailable(
                "ORD-130",
                "CUST-130",
                "customer130@example.com",
                List.of(new StockUnavailableItem("SKU-004", 2, 0), new StockUnavailableItem("SKU-005", 5, 1)));

        consumer.onStockUnavailableEventV1(payload, null);

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-130", NotificationType.STOCK_UNAVAILABLE)
                .orElseThrow();
        assertEquals(List.of("SKU-004", "SKU-005"), saved.getSkus());
        assertEquals(NotificationStatus.SENT, saved.getStatus());
    }
}
