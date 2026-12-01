package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.arcadiaeditions.notifications.consumer.config.DockerComposeInitializer;
import com.arcadiaeditions.notifications.consumer.config.NotificationDeliveryStub;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import com.arcadiaeditions.notifications.consumer.events.avro.StockUnavailableNotificationSent;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailable;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailableItem;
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
 * place-order-flow, notifications side, over Kafka (ZFL 228-234, 340-345). A StockUnavailable message for C-14
 * (ORD-014, no row) publishes StockUnavailableNotificationSent with [SKU-005] once, after commit (ADR 0003); the same
 * kind of message for C-13 (ORD-013, SENT row) publishes nothing. The test starts the stock-unavailable binding that
 * application-test.yml leaves stopped.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"spring.cloud.stream.bindings.stock-unavailable-event-v1-in-0.consumer.auto-startup=true"})
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class PlaceOrderFlowStockGoneIntegrationTest {

    static final String STOCK_UNAVAILABLE_TOPIC = "orders-checkout.stock-unavailable.event.avro.v1";
    static final String STOCK_UNAVAILABLE_NOTIFICATION_SENT_TOPIC =
            "notifications-consumer.stock-unavailable-notification-sent.event.avro.v1";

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
                "place-order-flow-stock-gone-it-",
                STOCK_UNAVAILABLE_NOTIFICATION_SENT_TOPIC);
    }

    @AfterEach
    void cleanup() {
        kafka.close();
    }

    @Test
    void stockUnavailableForC14PublishesStockUnavailableNotificationSentOnce() {
        // C-14 shape (no row yet, SKU-005) on a fresh order id: independent of data.sql and of other contexts
        String orderId = NotificationSeed.freshOrderId();
        kafka.publish(
                STOCK_UNAVAILABLE_TOPIC, stockUnavailable(orderId, "CUST-014", "customer014@example.com", "SKU-005"));

        awaitSent(orderId);
        kafka.pollFor(Duration.ofSeconds(3));
        var sent = sentFor(orderId);
        assertEquals(1, sent.size());
        var event = sent.getFirst();
        assertEquals("CUST-014", event.getCustomerId().toString());
        assertEquals("customer014@example.com", event.getRecipient().toString());
        assertEquals("EMAIL", event.getChannel().toString());
        assertEquals(
                List.of("SKU-005"),
                event.getSkus().stream().map(CharSequence::toString).toList());
        assertNotNull(event.getNotificationId());
        assertNotNull(event.getSentAt());
        assertEquals(1, deliveriesTo("customer014@example.com"));
    }

    @Test
    void stockUnavailableForC13RedeliveryPublishesNothing() {
        // C-13 shape (STOCK_UNAVAILABLE SENT [SKU-004]) seeded under a fresh order id, not read from data.sql
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "c13-" + orderId + "@example.com";
        NotificationSeed.sent(
                notificationRepository,
                orderId,
                "CUST-013",
                recipient,
                NotificationType.STOCK_UNAVAILABLE,
                List.of("SKU-004"));
        kafka.publish(STOCK_UNAVAILABLE_TOPIC, stockUnavailable(orderId, "CUST-013", recipient, "SKU-004"));
        // a later message on the same topic proves the first was consumed
        String markerOrderId = NotificationSeed.freshOrderId();
        kafka.publish(
                STOCK_UNAVAILABLE_TOPIC, stockUnavailable(markerOrderId, "CUST-IT", "marker@example.com", "SKU-001"));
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

    private static StockUnavailable stockUnavailable(String orderId, String customerId, String email, String sku) {
        return new StockUnavailable(orderId, customerId, email, List.of(new StockUnavailableItem(sku, 3, 1)));
    }

    private List<StockUnavailableNotificationSent> awaitSent(String orderId) {
        return kafka.awaitByOrderId(orderId, StockUnavailableNotificationSent::getOrderId);
    }

    private List<StockUnavailableNotificationSent> sentFor(String orderId) {
        return kafka.byOrderId(orderId, StockUnavailableNotificationSent::getOrderId);
    }
}
