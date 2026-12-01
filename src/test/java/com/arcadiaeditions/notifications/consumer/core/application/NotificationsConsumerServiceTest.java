package com.arcadiaeditions.notifications.consumer.core.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.arcadiaeditions.notifications.consumer.config.*;
import com.arcadiaeditions.notifications.consumer.core.application.mappers.*;
import com.arcadiaeditions.notifications.consumer.core.domain.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.*;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderConfirmationSent;
import com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory.*;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Acceptance Test for NotificationsConsumerService.
 */
class NotificationsConsumerServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    NotificationsConsumerServiceImpl notificationsConsumerService = context.notificationsConsumerService();

    NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    /** C-12 first delivery: ORD-012 has no Notification. */
    @Test
    void sendOrderConfirmationTest() {
        var input = new SendOrderConfirmationInput()
                .setOrderId("ORD-012")
                .setCustomerId("CUST-012")
                .setCustomerEmail("customer012@example.com");

        var result = notificationsConsumerService.sendOrderConfirmation(input);

        var now = Instant.parse("2026-10-14T10:00:00Z");
        assertEquals(NotificationType.ORDER_CONFIRMATION, result.getType());
        assertEquals(NotificationChannel.EMAIL, result.getChannel());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals("ORD-012", result.getOrderId());
        assertEquals("CUST-012", result.getCustomerId());
        assertEquals("customer012@example.com", result.getRecipient());
        assertEquals("Your order ORD-012 is confirmed", result.getSubject());
        assertEquals("Your order ORD-012 is confirmed and on its way.", result.getBody());
        assertEquals(now, result.getCreatedAt());
        assertEquals(now, result.getSentAt());
        assertNull(result.getFailedAt());
        assertNull(result.getFailureReason());
        assertEquals(7, UUID.fromString(result.getNotificationId()).version());

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-012", NotificationType.ORDER_CONFIRMATION)
                .orElseThrow();
        assertEquals(result.getNotificationId(), saved.getNotificationId());
        assertEquals(NotificationStatus.SENT, saved.getStatus());

        var requests = context.getNotificationDeliveryStub().requests();
        assertEquals(1, requests.size());
        assertEquals("customer012@example.com", requests.get(0).recipient());
        assertEquals(NotificationChannel.EMAIL, requests.get(0).channel());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(1, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (OrderConfirmationSent)
                producer.getOnOrderConfirmationSentCapturedMessages().get(0).getPayload();
        assertEquals(result.getNotificationId(), event.getNotificationId());
        assertEquals("ORD-012", event.getOrderId());
    }

    /** C-01 redelivery: already SENT, returned as is, no delivery, no event. */
    @Test
    void sendOrderConfirmationRedeliveryOfSentIsNoOp() {
        var input = new SendOrderConfirmationInput()
                .setOrderId("ORD-001")
                .setCustomerId("CUST-001")
                .setCustomerEmail("customer@example.com");
        var before = notificationRepository
                .findByOrderIdAndType("ORD-001", NotificationType.ORDER_CONFIRMATION)
                .orElseThrow();

        var result = notificationsConsumerService.sendOrderConfirmation(input);

        assertEquals(before.getNotificationId(), result.getNotificationId());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals(Instant.parse("2026-09-26T13:06:50Z"), result.getSentAt());
        assertEquals(0, context.getNotificationDeliveryStub().requests().size());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(0, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
    }

    /** Redelivery of a FAILED confirmation (C-31/C-32 style) returns it, no event. */
    @Test
    void sendOrderConfirmationRedeliveryOfFailedIsNoOp() {
        var failed = notificationRepository
                .findByOrderIdAndType("ORD-001", NotificationType.ORDER_CONFIRMATION)
                .orElseThrow()
                .setStatus(NotificationStatus.FAILED)
                .setFailedAt(Instant.parse("2026-09-26T13:06:50Z"))
                .setFailureReason("mailbox_unavailable");
        notificationRepository.save(failed);
        var input = new SendOrderConfirmationInput()
                .setOrderId("ORD-001")
                .setCustomerId("CUST-001")
                .setCustomerEmail("customer@example.com");

        var result = notificationsConsumerService.sendOrderConfirmation(input);

        assertEquals(NotificationStatus.FAILED, result.getStatus());
        assertEquals(0, context.getNotificationDeliveryStub().requests().size());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(0, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
    }

    @Test
    void sendStockUnavailableNotificationTest() { // TODO: implement this test
    }

    @Test
    void sendOrderCancelledNotificationTest() { // TODO: implement this test
    }

    /** Spring builds the service on the test profile; that context must supply the same fixed Clock. */
    @Test
    void springTestContextSuppliesTheFixedClock() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().setActiveProfiles("test");
            ctx.register(ClockConfiguration.class, TestClockConfiguration.class);
            ctx.refresh();
            var clock = ctx.getBean(Clock.class);
            assertSame(TestClock.FIXED, clock);
            assertEquals(Instant.parse("2026-10-14T10:00:00Z"), clock.instant());
        }
    }

    @Test
    void mainClockIsSystemUtc() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(ClockConfiguration.class);
            ctx.refresh();
            var clock = ctx.getBean(Clock.class);
            assertEquals(ZoneOffset.UTC, clock.getZone());
            assertNotEquals(Instant.parse("2026-10-14T10:00:00Z"), clock.instant());
        }
    }
}
