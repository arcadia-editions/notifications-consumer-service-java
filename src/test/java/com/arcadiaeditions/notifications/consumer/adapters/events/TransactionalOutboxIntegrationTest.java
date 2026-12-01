package com.arcadiaeditions.notifications.consumer.adapters.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.config.DockerComposeInitializer;
import com.arcadiaeditions.notifications.consumer.config.NotificationDeliveryStub;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.core.inbound.NotificationsConsumerService;
import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.SendOrderConfirmationInput;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import com.arcadiaeditions.notifications.consumer.events.avro.OrderConfirmationSent;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transactional outbox (ADR 0003, ZDL 118-120, 131-139): sendOrderConfirmation for C-12 (ORD-012) in a transaction
 * that rolls back leaves no Notification, no event_publication row and nothing on the topic; after commit
 * OrderConfirmationSent arrives on Kafka and its publication is completed. Not @Transactional at class level: the
 * binder threads must see the commits.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class TransactionalOutboxIntegrationTest {

    static final String ORDER_CONFIRMATION_SENT_TOPIC = "notifications-consumer.order-confirmation-sent.event.avro.v1";
    static final Duration TIMEOUT = KafkaTestSupport.TIMEOUT;

    @Autowired
    NotificationsConsumerService service;

    @Autowired
    NotificationRepository notificationRepository;

    @Autowired
    NotificationDeliveryStub delivery;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    @Value("${SCHEMA_REGISTRY_URL}")
    String schemaRegistryUrl;

    KafkaTestSupport kafka;

    @BeforeEach
    void setup() {
        delivery.reset();
        kafka = new KafkaTestSupport(bootstrapServers, schemaRegistryUrl, "outbox-it-", ORDER_CONFIRMATION_SENT_TOPIC);
    }

    @AfterEach
    void cleanup() {
        kafka.close();
    }

    @Test
    void rollbackLeavesNoNotificationNoPublicationAndNothingOnKafka() {
        // C-12 as is: no row. event_publication outlives runs (the Kafka flow test commits ORD-012 too): compare with
        // before
        int publicationsBefore = publicationsFor("ORD-012");
        transactionTemplate.executeWithoutResult(status -> {
            service.sendOrderConfirmation(input("ORD-012", "CUST-012", "customer012@example.com"));
            status.setRollbackOnly();
        });

        assertEquals(
                0,
                notificationRepository.findAll().stream()
                        .filter(n -> "ORD-012".equals(n.getOrderId()))
                        .count());
        assertEquals(publicationsBefore, publicationsFor("ORD-012"));
        // a later committed event proves the topic is being served; then wait a bounded time and look for ours
        String markerOrderId = "ORD-IT-" + UUID.randomUUID();
        transactionTemplate.executeWithoutResult(
                status -> service.sendOrderConfirmation(input(markerOrderId, "CUST-IT", "marker@example.com")));
        awaitSent(markerOrderId);
        kafka.pollFor(Duration.ofSeconds(3));
        assertTrue(sentFor("ORD-012").isEmpty(), "rolled back: nothing on the topic");
        assertEquals(publicationsBefore, publicationsFor("ORD-012"));
    }

    @Test
    void commitPublishesOrderConfirmationSentAndCompletesThePublication() {
        // a fresh orderId: ORD-012 belongs to the Kafka flow test, and rows persist across tests
        String orderId = "ORD-IT-" + UUID.randomUUID();

        var notification = transactionTemplate.execute(
                status -> service.sendOrderConfirmation(input(orderId, "CUST-012", "customer012@example.com")));

        assertEquals(NotificationStatus.SENT, notification.getStatus());
        assertTrue(notificationRepository
                .findByOrderIdAndType(orderId, notification.getType())
                .isPresent());
        var sent = awaitSent(orderId);
        assertEquals(1, sent.size());
        assertEquals(
                notification.getNotificationId(),
                sent.getFirst().getNotificationId().toString());
        Awaitility.await().atMost(TIMEOUT).untilAsserted(() -> {
            assertEquals(1, publicationsFor(orderId));
            assertEquals(1, completedPublicationsFor(orderId));
        });
    }

    private int publicationsFor(String orderId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from event_publication where serialized_event like ?",
                Integer.class,
                "%" + orderId + "%");
    }

    private int completedPublicationsFor(String orderId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from event_publication where completion_date is not null and serialized_event like ?",
                Integer.class,
                "%" + orderId + "%");
    }

    private static SendOrderConfirmationInput input(String orderId, String customerId, String email) {
        return new SendOrderConfirmationInput()
                .setOrderId(orderId)
                .setCustomerId(customerId)
                .setCustomerEmail(email);
    }

    private List<OrderConfirmationSent> awaitSent(String orderId) {
        return kafka.awaitByOrderId(orderId, OrderConfirmationSent::getOrderId);
    }

    private List<OrderConfirmationSent> sentFor(String orderId) {
        return kafka.byOrderId(orderId, OrderConfirmationSent::getOrderId);
    }
}
