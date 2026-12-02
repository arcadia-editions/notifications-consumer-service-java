package com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory;

import com.arcadiaeditions.notifications.consumer.config.ServicesInMemoryConfig;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * In-memory twin of {@code NotificationRepository.findByOrderIdAndType}. Loads the same JSON fixtures the service
 * tests use (data/jpa/Notification, mirrors of data.sql C-01 and C-13).
 */
class NotificationRepositoryInMemoryTest {

    private final ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    private NotificationRepository notificationRepository;

    @BeforeEach
    void setUp() {
        context.reloadTestData();
        notificationRepository = context.notificationRepository();
    }

    @Test
    void findByOrderIdAndTypeTest() {
        // data/jpa/Notification/1.json, data.sql C-01: NTF-001, ORD-001, ORDER_CONFIRMATION SENT, id 1
        var confirmation = notificationRepository
                .findByOrderIdAndType("ORD-001", NotificationType.ORDER_CONFIRMATION)
                .orElseThrow();
        Assertions.assertEquals(1L, confirmation.getId());
        Assertions.assertEquals("NTF-001", confirmation.getNotificationId());
        Assertions.assertEquals("CUST-001", confirmation.getCustomerId());
        Assertions.assertEquals("ORD-001", confirmation.getOrderId());
        Assertions.assertEquals(List.of(), confirmation.getSkus());
        Assertions.assertEquals(NotificationType.ORDER_CONFIRMATION, confirmation.getType());
        Assertions.assertEquals(NotificationChannel.EMAIL, confirmation.getChannel());
        Assertions.assertEquals(NotificationStatus.SENT, confirmation.getStatus());
        Assertions.assertEquals("Your order ORD-001 is confirmed", confirmation.getSubject());
        Assertions.assertEquals("Your order ORD-001 is confirmed and on its way.", confirmation.getBody());
        Assertions.assertEquals("customer@example.com", confirmation.getRecipient());
        Assertions.assertEquals(Instant.parse("2026-09-26T13:06:40Z"), confirmation.getCreatedAt());
        Assertions.assertEquals(Instant.parse("2026-09-26T13:06:50Z"), confirmation.getSentAt());
        Assertions.assertNull(confirmation.getFailedAt());
        Assertions.assertNull(confirmation.getFailureReason());

        // data/jpa/Notification/7.json, data.sql C-13: NTF-007, ORD-013, STOCK_UNAVAILABLE SENT [SKU-004], id 301
        var unavailable = notificationRepository
                .findByOrderIdAndType("ORD-013", NotificationType.STOCK_UNAVAILABLE)
                .orElseThrow();
        Assertions.assertEquals(301L, unavailable.getId());
        Assertions.assertEquals("NTF-007", unavailable.getNotificationId());
        Assertions.assertEquals("CUST-013", unavailable.getCustomerId());
        Assertions.assertEquals("ORD-013", unavailable.getOrderId());
        Assertions.assertEquals(List.of("SKU-004"), unavailable.getSkus());
        Assertions.assertEquals(NotificationType.STOCK_UNAVAILABLE, unavailable.getType());
        Assertions.assertEquals(NotificationChannel.EMAIL, unavailable.getChannel());
        Assertions.assertEquals(NotificationStatus.SENT, unavailable.getStatus());
        Assertions.assertEquals("Items unavailable for order ORD-013", unavailable.getSubject());
        Assertions.assertEquals(
                "Your order ORD-013 could not be placed: SKU-004 is no longer available.", unavailable.getBody());
        Assertions.assertEquals("customer013@example.com", unavailable.getRecipient());
        Assertions.assertEquals(Instant.parse("2026-10-14T09:55:13Z"), unavailable.getCreatedAt());
        Assertions.assertEquals(Instant.parse("2026-10-14T09:55:23Z"), unavailable.getSentAt());
        Assertions.assertNull(unavailable.getFailedAt());
        Assertions.assertNull(unavailable.getFailureReason());

        // same orderId, another type: the key is orderId + type
        Assertions.assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-001", NotificationType.STOCK_UNAVAILABLE)
                .isEmpty());
        Assertions.assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-013", NotificationType.ORDER_CONFIRMATION)
                .isEmpty());
    }
}
