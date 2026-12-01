package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.arcadiaeditions.notifications.consumer.config.DockerComposeInitializer;
import com.arcadiaeditions.notifications.consumer.config.NotificationDeliveryStub;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderConfirmationSent;
import com.arcadiaeditions.payments.processing.events.avro.PaymentCaptured;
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
 * place-order-flow, notifications side, over Kafka (ZFL 207-213, 340-345). A PaymentCaptured message for C-12
 * (ORD-012, no row) publishes OrderConfirmationSent once, after commit (ADR 0003); the same kind of message for C-01
 * (ORD-001, SENT row) publishes nothing. Confluent wire format against the compose Schema Registry
 * (KafkaTestSupport). Rows come from the test itself (NotificationSeed), not from data.sql. The test starts the payment-captured binding that application-test.yml leaves stopped.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"spring.cloud.stream.bindings.payment-captured-event-v1-in-0.consumer.auto-startup=true"})
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class PlaceOrderFlowCompletedIntegrationTest {

    static final String PAYMENT_CAPTURED_TOPIC = "payments-processing.payment-captured.event.avro.v1";
    static final String ORDER_CONFIRMATION_SENT_TOPIC = "notifications-consumer.order-confirmation-sent.event.avro.v1";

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
                bootstrapServers, schemaRegistryUrl, "place-order-flow-completed-it-", ORDER_CONFIRMATION_SENT_TOPIC);
    }

    @AfterEach
    void cleanup() {
        kafka.close();
    }

    @Test
    void paymentCapturedForC12PublishesOrderConfirmationSentOnce() {
        // C-12 shape (no row yet, CUST-012) on a fresh order id: independent of data.sql and of other contexts
        String orderId = NotificationSeed.freshOrderId();
        kafka.publish(PAYMENT_CAPTURED_TOPIC, paymentCaptured(orderId, "CUST-012", "customer012@example.com"));

        awaitSent(orderId);
        kafka.pollFor(Duration.ofSeconds(3));
        var sent = sentFor(orderId);
        assertEquals(1, sent.size());
        var event = sent.getFirst();
        assertEquals("CUST-012", event.getCustomerId().toString());
        assertEquals("customer012@example.com", event.getRecipient().toString());
        assertEquals("EMAIL", event.getChannel().toString());
        assertNotNull(event.getNotificationId());
        assertNotNull(event.getSentAt());
        assertEquals(1, deliveriesTo("customer012@example.com"));
    }

    @Test
    void paymentCapturedForC01RedeliveryPublishesNothing() {
        // C-01 shape (ORDER_CONFIRMATION SENT) seeded under a fresh order id, not read from data.sql
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "c01-" + orderId + "@example.com";
        NotificationSeed.sent(
                notificationRepository, orderId, "CUST-001", recipient, NotificationType.ORDER_CONFIRMATION, List.of());
        kafka.publish(PAYMENT_CAPTURED_TOPIC, paymentCaptured(orderId, "CUST-001", recipient));
        // a later message on the same topic proves the first was consumed
        String markerOrderId = NotificationSeed.freshOrderId();
        kafka.publish(PAYMENT_CAPTURED_TOPIC, paymentCaptured(markerOrderId, "CUST-IT", "marker@example.com"));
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

    private static PaymentCaptured paymentCaptured(String orderId, String customerId, String email) {
        return new PaymentCaptured(orderId, customerId, email, 42.0, "EUR", "PSP-" + orderId, "2026-10-14T09:59:00Z");
    }

    private List<OrderConfirmationSent> awaitSent(String orderId) {
        return kafka.awaitByOrderId(orderId, OrderConfirmationSent::getOrderId);
    }

    private List<OrderConfirmationSent> sentFor(String orderId) {
        return kafka.byOrderId(orderId, OrderConfirmationSent::getOrderId);
    }
}
