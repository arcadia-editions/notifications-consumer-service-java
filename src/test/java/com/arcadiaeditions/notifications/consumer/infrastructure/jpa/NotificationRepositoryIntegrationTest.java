package com.arcadiaeditions.notifications.consumer.infrastructure.jpa;

import com.arcadiaeditions.notifications.consumer.core.domain.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class NotificationRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Autowired
    EntityManager entityManager;

    @Autowired
    NotificationRepository notificationRepository;

    @Test
    void findAllTest() {
        var results = notificationRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var notification = notificationRepository.findById(id).orElseThrow();
        Assertions.assertNotNull(notification.getId());
        Assertions.assertNotNull(notification.getVersion());
    }

    @Test
    void findByOrderIdAndTypeTest() {
        // data.sql C-01: NTF-001, ORD-001, ORDER_CONFIRMATION SENT, id 1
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

        // data.sql C-13: NTF-007, ORD-013, STOCK_UNAVAILABLE SENT [SKU-004], id 1 + 6*50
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

    @Test
    void saveTest() {
        Notification notification = new Notification();
        notification.setNotificationId("");
        notification.setCustomerId("");
        notification.setOrderId("");
        notification.setSkus(List.of(""));
        notification.setType(NotificationType.values()[0]);
        notification.setChannel(NotificationChannel.values()[0]);
        notification.setStatus(NotificationStatus.values()[0]);
        notification.setSubject("");
        notification.setBody("");
        notification.setRecipient("");
        notification.setCreatedAt(Instant.now());
        notification.setSentAt(Instant.now());
        notification.setFailedAt(Instant.now());
        notification.setFailureReason("");

        // Persist aggregate root
        var created = notificationRepository.save(notification);

        // reloading to get relationships persisted by id
        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var notification = notificationRepository.findById(id).orElseThrow();
        // timestamp(6) with time zone keeps microseconds. Assert the value set, not Instant.now().
        var timestamp = Instant.parse("2026-10-14T10:00:00.123456789Z").truncatedTo(ChronoUnit.MICROS);
        notification.setNotificationId("");
        notification.setCustomerId("");
        notification.setOrderId("");
        notification.setSkus(List.of(""));
        notification.setType(NotificationType.values()[0]);
        notification.setChannel(NotificationChannel.values()[0]);
        notification.setStatus(NotificationStatus.values()[0]);
        notification.setSubject("");
        notification.setBody("");
        notification.setRecipient("");
        notification.setCreatedAt(timestamp);
        notification.setSentAt(timestamp);
        notification.setFailedAt(timestamp);
        notification.setFailureReason("");

        notification = notificationRepository.save(notification);
        entityManager.flush();
        entityManager.refresh(notification);
        Assertions.assertEquals("", notification.getNotificationId());
        Assertions.assertEquals("", notification.getCustomerId());
        Assertions.assertEquals("", notification.getOrderId());
        Assertions.assertEquals(List.of(""), notification.getSkus());
        Assertions.assertEquals(NotificationType.values()[0], notification.getType());
        Assertions.assertEquals(NotificationChannel.values()[0], notification.getChannel());
        Assertions.assertEquals(NotificationStatus.values()[0], notification.getStatus());
        Assertions.assertEquals("", notification.getSubject());
        Assertions.assertEquals("", notification.getBody());
        Assertions.assertEquals("", notification.getRecipient());
        Assertions.assertEquals(timestamp, notification.getCreatedAt());
        Assertions.assertEquals(timestamp, notification.getSentAt());
        Assertions.assertEquals(timestamp, notification.getFailedAt());
        Assertions.assertEquals("", notification.getFailureReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        notificationRepository.deleteById(id);
        var notFound = notificationRepository.findById(id);
        Assertions.assertFalse(notFound.isPresent());
    }
}
