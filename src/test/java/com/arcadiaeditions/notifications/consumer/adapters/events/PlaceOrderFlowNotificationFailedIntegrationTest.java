package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.arcadiaeditions.notifications.consumer.config.DockerComposeInitializer;
import com.arcadiaeditions.notifications.consumer.config.NotificationDeliveryStub;
import com.arcadiaeditions.notifications.consumer.events.avro.NotificationDeliveryFailed;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCancelled;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailable;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailableItem;
import com.arcadiaeditions.payments.processing.events.avro.PaymentCaptured;
import java.time.Duration;
import java.util.List;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * place-order-flow, notifications side, over Kafka (ZFL 336-345). With the delivery stub failing, each consumed event
 * (C-34 PaymentCaptured, C-35 StockUnavailable, C-36 OrderCancelled) publishes NotificationDeliveryFailed with its
 * type and the reason, and nothing on the three sent topics. The test starts the three consumer bindings that
 * application-test.yml leaves stopped.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
            "spring.cloud.stream.bindings.payment-captured-event-v1-in-0.consumer.auto-startup=true",
            "spring.cloud.stream.bindings.stock-unavailable-event-v1-in-0.consumer.auto-startup=true",
            "spring.cloud.stream.bindings.order-cancelled-event-v1-in-0.consumer.auto-startup=true"
        })
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class PlaceOrderFlowNotificationFailedIntegrationTest {

    static final String PAYMENT_CAPTURED_TOPIC = "payments-processing.payment-captured.event.avro.v1";
    static final String STOCK_UNAVAILABLE_TOPIC = "orders-checkout.stock-unavailable.event.avro.v1";
    static final String ORDER_CANCELLED_TOPIC = "orders-checkout.order-cancelled.event.avro.v1";
    static final String FAILED_TOPIC = "notifications-consumer.notification-delivery-failed.event.avro.v1";
    static final String REASON = "mailbox_unavailable";

    @Autowired
    NotificationDeliveryStub delivery;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    @Value("${SCHEMA_REGISTRY_URL}")
    String schemaRegistryUrl;

    KafkaTestSupport kafka;
    KafkaTestSupport sentKafka;

    @BeforeEach
    void setup() {
        delivery.reset();
        delivery.failWith(REASON);
        kafka = new KafkaTestSupport(
                bootstrapServers, schemaRegistryUrl, "place-order-flow-notification-failed-it-", FAILED_TOPIC);
        sentKafka = new KafkaTestSupport(
                bootstrapServers,
                schemaRegistryUrl,
                "place-order-flow-notification-failed-sent-it-",
                "notifications-consumer.order-confirmation-sent.event.avro.v1",
                "notifications-consumer.stock-unavailable-notification-sent.event.avro.v1",
                "notifications-consumer.order-cancelled-notification-sent.event.avro.v1");
    }

    @AfterEach
    void cleanup() {
        kafka.close();
        sentKafka.close();
        delivery.reset();
    }

    @Test
    void paymentCapturedForC34PublishesDeliveryFailedOfOrderConfirmation() {
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "customer034@fail.invalid";
        kafka.publish(
                PAYMENT_CAPTURED_TOPIC,
                new PaymentCaptured(
                        orderId, "CUST-034", recipient, 42.0, "EUR", "PSP-" + orderId, "2026-10-14T09:59:00Z"));

        assertFailed(orderId, "CUST-034", recipient, "ORDER_CONFIRMATION");
    }

    @Test
    void stockUnavailableForC35PublishesDeliveryFailedOfStockUnavailable() {
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "customer035@fail.invalid";
        kafka.publish(
                STOCK_UNAVAILABLE_TOPIC,
                new StockUnavailable(
                        orderId, "CUST-035", recipient, List.of(new StockUnavailableItem("SKU-004", 3, 1))));

        assertFailed(orderId, "CUST-035", recipient, "STOCK_UNAVAILABLE");
    }

    @Test
    void orderCancelledForC36PublishesDeliveryFailedOfOrderCancelled() {
        String orderId = NotificationSeed.freshOrderId();
        String recipient = "customer036@fail.invalid";
        kafka.publish(
                ORDER_CANCELLED_TOPIC,
                new OrderCancelled(orderId, 1, "CUST-036", recipient, "PAYMENT_DECLINED", "2026-10-14T10:00:00Z"));

        assertFailed(orderId, "CUST-036", recipient, "ORDER_CANCELLED");
    }

    private void assertFailed(String orderId, String customerId, String recipient, String type) {
        List<NotificationDeliveryFailed> failed = kafka.awaitByOrderId(orderId, NotificationDeliveryFailed::getOrderId);
        kafka.pollFor(Duration.ofSeconds(3));
        failed = kafka.byOrderId(orderId, NotificationDeliveryFailed::getOrderId);
        assertEquals(1, failed.size());
        var event = failed.getFirst();
        assertEquals(type, event.getType().toString());
        assertEquals(REASON, event.getReason().toString());
        assertEquals(customerId, event.getCustomerId().toString());
        assertEquals(recipient, event.getRecipient().toString());
        assertNotNull(event.getNotificationId());
        assertNotNull(event.getFailedAt());
        sentKafka.pollFor(Duration.ofSeconds(1));
        assertEquals(
                0,
                sentKafka
                        .<GenericRecord>byOrderId(orderId, r -> r.get("orderId").toString())
                        .size(),
                "nothing on the sent topics");
    }
}
