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
import com.arcadiaeditions.notifications.consumer.events.avro.NotificationDeliveryFailed;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderCancelledNotificationSent;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderConfirmationSent;
import com.arcadiaeditions.notifications.consumer.events.avro.StockUnavailableNotificationSent;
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

    private static SendStockUnavailableNotificationInput stockInput(String n, String... skus) {
        var items = new java.util.ArrayList<StockUnavailableItemInput>();
        for (var sku : skus) {
            items.add(new StockUnavailableItemInput().setSku(sku));
        }
        return new SendStockUnavailableNotificationInput()
                .setOrderId("ORD-" + n)
                .setCustomerId("CUST-" + n)
                .setCustomerEmail("customer" + n + "@example.com")
                .setUnavailableItems(items);
    }

    /** C-14 first delivery: ORD-014 has no Notification. */
    @Test
    void sendStockUnavailableNotificationTest() {
        var result = notificationsConsumerService.sendStockUnavailableNotification(stockInput("014", "SKU-005"));

        var now = Instant.parse("2026-10-14T10:00:00Z");
        assertEquals(NotificationType.STOCK_UNAVAILABLE, result.getType());
        assertEquals(NotificationChannel.EMAIL, result.getChannel());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals("ORD-014", result.getOrderId());
        assertEquals("CUST-014", result.getCustomerId());
        assertEquals("customer014@example.com", result.getRecipient());
        assertEquals(java.util.List.of("SKU-005"), result.getSkus());
        assertEquals("Items unavailable for order ORD-014", result.getSubject());
        assertEquals("Your order ORD-014 could not be placed: SKU-005 is no longer available.", result.getBody());
        assertEquals(now, result.getCreatedAt());
        assertEquals(now, result.getSentAt());
        assertNull(result.getFailedAt());
        assertNull(result.getFailureReason());
        assertEquals(7, UUID.fromString(result.getNotificationId()).version());

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-014", NotificationType.STOCK_UNAVAILABLE)
                .orElseThrow();
        assertEquals(result.getNotificationId(), saved.getNotificationId());

        var requests = context.getNotificationDeliveryStub().requests();
        assertEquals(1, requests.size());
        assertEquals("customer014@example.com", requests.get(0).recipient());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                1,
                producer.getOnStockUnavailableNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (StockUnavailableNotificationSent) producer.getOnStockUnavailableNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(result.getNotificationId(), event.getNotificationId());
        assertEquals("ORD-014", event.getOrderId());
        assertEquals(
                java.util.List.of("SKU-005"),
                event.getSkus().stream().map(Object::toString).toList());
    }

    /** C-30: two SKUs, joined in the body with "are". */
    @Test
    void sendStockUnavailableNotificationWithTwoSkus() {
        var result =
                notificationsConsumerService.sendStockUnavailableNotification(stockInput("099", "SKU-004", "SKU-005"));

        assertEquals(java.util.List.of("SKU-004", "SKU-005"), result.getSkus());
        assertEquals(
                "Your order ORD-099 could not be placed: SKU-004, SKU-005 are no longer available.", result.getBody());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        var event = (StockUnavailableNotificationSent) producer.getOnStockUnavailableNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(2, event.getSkus().size());
    }

    /** C-13 redelivery: already SENT, returned as is, no delivery, no event. */
    @Test
    void sendStockUnavailableNotificationRedeliveryIsNoOp() {
        var before = notificationRepository
                .findByOrderIdAndType("ORD-013", NotificationType.STOCK_UNAVAILABLE)
                .orElseThrow();

        var result = notificationsConsumerService.sendStockUnavailableNotification(stockInput("013", "SKU-004"));

        assertEquals(before.getNotificationId(), result.getNotificationId());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals(0, context.getNotificationDeliveryStub().requests().size());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                0,
                producer.getOnStockUnavailableNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
    }

    private SendOrderCancelledNotificationInput cancelledInput(String n, String reason) {
        return new SendOrderCancelledNotificationInput()
                .setOrderId("ORD-" + n)
                .setCustomerId("CUST-" + n)
                .setReason(reason)
                .setCustomerEmail("customer" + n + "@example.com");
    }

    /** C-03 first delivery: ORD-003 has no Notification. */
    @Test
    void sendOrderCancelledNotificationTest() {
        var result =
                notificationsConsumerService.sendOrderCancelledNotification(cancelledInput("003", "PAYMENT_DECLINED"));

        var now = Instant.parse("2026-10-14T10:00:00Z");
        assertEquals(NotificationType.ORDER_CANCELLED, result.getType());
        assertEquals(NotificationChannel.EMAIL, result.getChannel());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals("ORD-003", result.getOrderId());
        assertEquals("CUST-003", result.getCustomerId());
        assertEquals("customer003@example.com", result.getRecipient());
        assertEquals("Your order ORD-003 was cancelled", result.getSubject());
        assertEquals("Your order ORD-003 was cancelled: PAYMENT_DECLINED. No payment was captured.", result.getBody());
        assertEquals(now, result.getCreatedAt());
        assertEquals(now, result.getSentAt());
        assertNull(result.getFailedAt());
        assertNull(result.getFailureReason());
        assertEquals(7, UUID.fromString(result.getNotificationId()).version());

        var saved = notificationRepository
                .findByOrderIdAndType("ORD-003", NotificationType.ORDER_CANCELLED)
                .orElseThrow();
        assertEquals(result.getNotificationId(), saved.getNotificationId());

        var requests = context.getNotificationDeliveryStub().requests();
        assertEquals(1, requests.size());
        assertEquals("customer003@example.com", requests.get(0).recipient());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                1,
                producer.getOnOrderCancelledNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        var event = (OrderCancelledNotificationSent) producer.getOnOrderCancelledNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(result.getNotificationId(), event.getNotificationId());
        assertEquals("ORD-003", event.getOrderId());
        assertEquals("PAYMENT_DECLINED", String.valueOf(event.getReason()));
    }

    /** Each other reason states itself in the body (texts of C-06, C-07, C-08, C-09). */
    @Test
    void sendOrderCancelledNotificationOtherReasons() {
        for (var reason : java.util.List.of("RESERVATION_EXPIRED", "PAYMENT_RETRY_EXHAUSTED", "PAYMENT_VOIDED")) {
            var result = notificationsConsumerService.sendOrderCancelledNotification(cancelledInput("040", reason));
            assertEquals(
                    "Your order ORD-040 was cancelled: " + reason + ". No payment was captured.", result.getBody());
            notificationRepository.deleteAll();
        }
    }

    /** C-33 first delivery, void refused: the body says the hold may still show (text of C-10). */
    @Test
    void sendOrderCancelledNotificationVoidFailed() {
        var result = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("033", "PAYMENT_VOID_FAILED"));

        assertEquals(
                "Your order ORD-033 was cancelled: PAYMENT_VOID_FAILED. No payment was captured, but the hold may"
                        + " still show on your statement until it is released.",
                result.getBody());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        var event = (OrderCancelledNotificationSent) producer.getOnOrderCancelledNotificationSentCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals("PAYMENT_VOID_FAILED", String.valueOf(event.getReason()));
    }

    /** C-06 redelivery: already SENT, returned as is, no delivery, no event. */
    @Test
    void sendOrderCancelledNotificationRedeliveryIsNoOp() {
        var before = notificationRepository
                .findByOrderIdAndType("ORD-006", NotificationType.ORDER_CANCELLED)
                .orElseThrow();

        var result = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("006", "RESERVATION_EXPIRED"));

        assertEquals(before.getNotificationId(), result.getNotificationId());
        assertEquals(NotificationStatus.SENT, result.getStatus());
        assertEquals(0, context.getNotificationDeliveryStub().requests().size());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                0,
                producer.getOnOrderCancelledNotificationSentCapturedMessages().size());
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
    }

    private void assertFailedOnly(
            Notification result, NotificationType type, String recipient, java.util.List<String> skus) {
        var now = Instant.parse("2026-10-14T10:00:00Z");
        assertEquals(NotificationStatus.FAILED, result.getStatus());
        assertEquals(now, result.getFailedAt());
        assertEquals("mailbox_unavailable", result.getFailureReason());
        assertNull(result.getSentAt());
        var saved = notificationRepository
                .findByOrderIdAndType(result.getOrderId(), type)
                .orElseThrow();
        assertEquals(NotificationStatus.FAILED, saved.getStatus());
        assertEquals("mailbox_unavailable", saved.getFailureReason());
        assertEquals(1, context.getNotificationDeliveryStub().requests().size());

        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                1, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        assertEquals(0, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0,
                producer.getOnStockUnavailableNotificationSentCapturedMessages().size());
        assertEquals(
                0,
                producer.getOnOrderCancelledNotificationSentCapturedMessages().size());
        var event = (NotificationDeliveryFailed) producer.getOnNotificationDeliveryFailedCapturedMessages()
                .get(0)
                .getPayload();
        assertEquals(result.getNotificationId(), event.getNotificationId());
        assertEquals(result.getOrderId(), event.getOrderId());
        assertEquals(result.getCustomerId(), event.getCustomerId());
        assertEquals(type.name(), String.valueOf(event.getType()));
        assertEquals("EMAIL", String.valueOf(event.getChannel()));
        assertEquals(recipient, event.getRecipient());
        assertEquals("mailbox_unavailable", event.getReason());
        assertEquals(now.toString(), String.valueOf(event.getFailedAt()));
        assertEquals(skus, event.getSkus().stream().map(Object::toString).toList());
    }

    /** C-34 first delivery failed. */
    @Test
    void sendOrderConfirmationFailedTest() {
        context.getNotificationDeliveryStub().failWith("mailbox_unavailable");
        var input = new SendOrderConfirmationInput()
                .setOrderId("ORD-034")
                .setCustomerId("CUST-034")
                .setCustomerEmail("customer034@fail.invalid");

        var result = notificationsConsumerService.sendOrderConfirmation(input);

        assertFailedOnly(result, NotificationType.ORDER_CONFIRMATION, "customer034@fail.invalid", java.util.List.of());
    }

    /** C-35 first delivery failed. */
    @Test
    void sendStockUnavailableNotificationFailedTest() {
        context.getNotificationDeliveryStub().failWith("mailbox_unavailable");
        var input = stockInput("035", "SKU-004").setCustomerEmail("customer035@fail.invalid");

        var result = notificationsConsumerService.sendStockUnavailableNotification(input);

        assertFailedOnly(
                result, NotificationType.STOCK_UNAVAILABLE, "customer035@fail.invalid", java.util.List.of("SKU-004"));
    }

    /** C-36 first delivery failed. */
    @Test
    void sendOrderCancelledNotificationFailedTest() {
        context.getNotificationDeliveryStub().failWith("mailbox_unavailable");
        var input = cancelledInput("036", "PAYMENT_DECLINED").setCustomerEmail("customer036@fail.invalid");

        var result = notificationsConsumerService.sendOrderCancelledNotification(input);

        assertFailedOnly(result, NotificationType.ORDER_CANCELLED, "customer036@fail.invalid", java.util.List.of());
    }

    /** C-32, C-31, C-08: redelivery on a FAILED row, no delivery, no event. */
    @Test
    void redeliveryOnFailedRowsIsNoOp() {
        var confirmation = notificationsConsumerService.sendOrderConfirmation(new SendOrderConfirmationInput()
                .setOrderId("ORD-032")
                .setCustomerId("CUST-032")
                .setCustomerEmail("customer032@example.com"));
        var stock = notificationsConsumerService.sendStockUnavailableNotification(stockInput("031", "SKU-004"));
        var cancelled = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("008", "PAYMENT_RETRY_EXHAUSTED"));

        for (var n : java.util.List.of(confirmation, stock, cancelled)) {
            assertEquals(NotificationStatus.FAILED, n.getStatus());
        }
        assertEquals(0, context.getNotificationDeliveryStub().requests().size());
        var producer = context.getEventsProducerInMemoryContext().notificationsConsumerEventsProducer();
        assertEquals(
                0, producer.getOnNotificationDeliveryFailedCapturedMessages().size());
        assertEquals(0, producer.getOnOrderConfirmationSentCapturedMessages().size());
        assertEquals(
                0,
                producer.getOnStockUnavailableNotificationSentCapturedMessages().size());
        assertEquals(
                0,
                producer.getOnOrderCancelledNotificationSentCapturedMessages().size());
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
