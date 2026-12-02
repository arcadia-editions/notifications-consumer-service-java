package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.config.DockerComposeInitializer;
import com.arcadiaeditions.notifications.consumer.config.NotificationDeliveryStub;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderCancelledNotificationSent;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCancelled;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * place-order-flow, notifications side, over Kafka (ZFL 322-334, 340-345). An OrderCancelled message for C-03
 * (PAYMENT_DECLINED) and one for C-33 (PAYMENT_VOID_FAILED, the body mentions the hold) publish
 * OrderCancelledNotificationSent with that reason; redelivery for C-06 publishes nothing. The test starts the
 * order-cancelled binding that application-test.yml leaves stopped.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"spring.cloud.stream.bindings.order-cancelled-event-v1-in-0.consumer.auto-startup=true"})
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class PlaceOrderFlowCancelledIntegrationTest {

    static final String ORDER_CANCELLED_TOPIC = "orders-checkout.order-cancelled.event.avro.v1";
    static final String ORDER_CANCELLED_NOTIFICATION_SENT_TOPIC =
            "notifications-consumer.order-cancelled-notification-sent.event.avro.v1";

    @Autowired
    NotificationDeliveryStub delivery;

    @Autowired
    NotificationRepository notificationRepository;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    @Value("${SCHEMA_REGISTRY_URL}")
    String schemaRegistryUrl;

    KafkaTestSupport kafka;

    @BeforeEach
    void setup() {
        delivery.reset();
        kafka = new KafkaTestSupport(
                bootstrapServers,
                schemaRegistryUrl,
                "place-order-flow-cancelled-it-",
                ORDER_CANCELLED_NOTIFICATION_SENT_TOPIC);
    }

    @AfterEach
    void cleanup() {
        kafka.close();
    }

    @Test
    void orderCancelledForC03PublishesNotificationSentWithPaymentDeclined() {
        // C-03 shape (no row yet, PAYMENT_DECLINED) on a fresh order id
        String orderId = NotificationSeed.freshOrderId();
        kafka.publish(
                ORDER_CANCELLED_TOPIC, cancelled(orderId, "CUST-003", "customer003@example.com", "PAYMENT_DECLINED"));

        awaitSent(orderId);
        kafka.pollFor(Duration.ofSeconds(3));
        var sent = sentFor(orderId);
        assertEquals(1, sent.size());
        var event = sent.getFirst();
        assertEquals("PAYMENT_DECLINED", event.getReason().toString());
        assertEquals("CUST-003", event.getCustomerId().toString());
        assertEquals("customer003@example.com", event.getRecipient().toString());
        assertEquals("EMAIL", event.getChannel().toString());
        assertNotNull(event.getNotificationId());
        assertNotNull(event.getSentAt());
        assertEquals(1, deliveriesTo("customer003@example.com"));
    }

    @Test
    void orderCancelledForC33PublishesNotificationSentWithVoidFailedAndBodyMentionsHold() {
        // C-33 shape (no row yet, PAYMENT_VOID_FAILED) on a fresh order id
        String orderId = NotificationSeed.freshOrderId();
        kafka.publish(
                ORDER_CANCELLED_TOPIC,
                cancelled(orderId, "CUST-033", "customer033@example.com", "PAYMENT_VOID_FAILED"));

        awaitSent(orderId);
        kafka.pollFor(Duration.ofSeconds(3));
        var sent = sentFor(orderId);
        assertEquals(1, sent.size());
        assertEquals("PAYMENT_VOID_FAILED", sent.getFirst().getReason().toString());
        var stored = notificationRepository
                .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                .orElseThrow();
        assertTrue(stored.getBody().contains("hold"), stored.getBody());
        assertEquals(1, deliveriesTo("customer033@example.com"));
    }

    @Test
    void orderCancelledForC06RedeliveryPublishesNothing() {
        // C-06 shape (ORDER_CANCELLED SENT) seeded under a fresh order id, not read from data.sql
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "c06-" + orderId + "@example.com";
        NotificationSeed.sent(
                notificationRepository, orderId, "CUST-006", recipient, NotificationType.ORDER_CANCELLED, List.of());
        kafka.publish(ORDER_CANCELLED_TOPIC, cancelled(orderId, "CUST-006", recipient, "RESERVATION_EXPIRED"));
        // a later message on the same topic proves the first was consumed
        String markerOrderId = NotificationSeed.freshOrderId();
        kafka.publish(
                ORDER_CANCELLED_TOPIC, cancelled(markerOrderId, "CUST-IT", "marker@example.com", "PAYMENT_DECLINED"));
        awaitSent(markerOrderId);
        kafka.pollFor(Duration.ofSeconds(5));

        assertEquals(0, sentFor(orderId).size(), "redelivery must publish nothing");
        assertEquals(0, deliveriesTo(recipient));
    }

    private long deliveriesTo(String recipient) {
        return delivery.requests().stream()
                .filter(r -> recipient.equals(r.recipient()))
                .count();
    }

    private static OrderCancelled cancelled(String orderId, String customerId, String email, String reason) {
        return new OrderCancelled(orderId, 1, customerId, email, reason, "2026-10-14T10:00:00Z");
    }

    private List<OrderCancelledNotificationSent> awaitSent(String orderId) {
        return kafka.awaitByOrderId(orderId, OrderCancelledNotificationSent::getOrderId);
    }

    private List<OrderCancelledNotificationSent> sentFor(String orderId) {
        return kafka.byOrderId(orderId, OrderCancelledNotificationSent::getOrderId);
    }
}
