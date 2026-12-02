package com.arcadiaeditions.notifications.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.asyncapi.client.OrderCancelledEventV1Consumer;
import com.arcadiaeditions.notifications.consumer.asyncapi.client.PaymentCapturedEventV1Consumer;
import com.arcadiaeditions.notifications.consumer.asyncapi.client.StockUnavailableEventV1Consumer;
import com.arcadiaeditions.notifications.consumer.asyncapi.provider.DefaultNotificationsConsumerEventsProducer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.config.BindingProperties;
import org.springframework.cloud.stream.config.BindingServiceProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/**
 * Bindings for the consumed payment-captured, stock-unavailable and order-cancelled channels (asyncapi-client.yml,
 * x-groupId {@code notifications_consumer}) and the produced confirmation, stock-unavailable notification,
 * cancellation and delivery-failed channels. Binding names come from the generated SDK: consumer function beans in
 * {@code asyncapi.client}, producer {@code *BindingName} fields in {@code asyncapi.provider}.
 *
 * <p>PaymentCaptured, StockUnavailable and OrderCancelled map the event and call the service. This test checks the
 * binding properties and that the context starts on the test stack (ADR 0004: Kafka 9592, Schema Registry 8581).
 * Message flow is covered by the PlaceOrderFlow*IntegrationTest classes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class KafkaBindingsIntegrationTest {

    private static final String GROUP = "notifications_consumer";

    @Autowired
    BindingServiceProperties bindings;

    @Autowired
    Environment environment;

    @Autowired
    ApplicationContext applicationContext;

    @Autowired
    DefaultNotificationsConsumerEventsProducer producer;

    @Test
    void consumerFunctionsReplaceTheArchetype() {
        String paymentCaptured = beanName(PaymentCapturedEventV1Consumer.class);
        String stockUnavailable = beanName(StockUnavailableEventV1Consumer.class);
        String orderCancelled = beanName(OrderCancelledEventV1Consumer.class);
        assertEquals(
                paymentCaptured + ";" + stockUnavailable + ";" + orderCancelled,
                environment.getProperty("spring.cloud.function.definition"));
        String legacy = environment.getProperty("spring.cloud.stream.function.definition");
        assertTrue(legacy == null || !legacy.contains("on-customer-event"), legacy);
        assertFalse(bindings.getBindings().containsKey("on-customer-event-out"));
    }

    @Test
    void producedBindingsHaveDestinationAndNativeEncoding() {
        assertProducer(
                producer.onOrderConfirmationSentBindingName,
                "notifications-consumer.order-confirmation-sent.event.avro.v1");
        assertProducer(
                producer.onStockUnavailableNotificationSentBindingName,
                "notifications-consumer.stock-unavailable-notification-sent.event.avro.v1");
        assertProducer(
                producer.onOrderCancelledNotificationSentBindingName,
                "notifications-consumer.order-cancelled-notification-sent.event.avro.v1");
        assertProducer(
                producer.onNotificationDeliveryFailedBindingName,
                "notifications-consumer.notification-delivery-failed.event.avro.v1");
    }

    @Test
    void consumedBindingsHaveTopicGroupAndNativeDecoding() {
        assertConsumer(
                beanName(PaymentCapturedEventV1Consumer.class) + "-in-0",
                "payments-processing.payment-captured.event.avro.v1");
        assertConsumer(
                beanName(StockUnavailableEventV1Consumer.class) + "-in-0",
                "orders-checkout.stock-unavailable.event.avro.v1");
        assertConsumer(
                beanName(OrderCancelledEventV1Consumer.class) + "-in-0",
                "orders-checkout.order-cancelled.event.avro.v1");
    }

    @Test
    void contextUsesTheTestStackAndConfluentAvro() {
        String registry = environment.getProperty("SCHEMA_REGISTRY_URL");
        assertNotNull(registry);
        assertTrue(registry.endsWith(":8581"), registry);
        assertEquals(registry, environment.getProperty("spring.kafka.properties.schema.registry.url"));
        assertEquals("true", environment.getProperty("spring.kafka.properties.specific.avro.reader"));
        String bootstrap = environment.getProperty("KAFKA_BOOTSTRAP_SERVERS");
        assertNotNull(bootstrap);
        assertTrue(bootstrap.endsWith(":9592"), bootstrap);
        assertEquals(
                "io.confluent.kafka.serializers.KafkaAvroSerializer",
                environment.getProperty("spring.kafka.producer.value-serializer"));
        assertEquals(
                "io.confluent.kafka.serializers.KafkaAvroDeserializer",
                environment.getProperty("spring.kafka.consumer.value-deserializer"));
    }

    private String beanName(Class<?> type) {
        String[] names = applicationContext.getBeanNamesForType(type);
        assertEquals(1, names.length, type.getSimpleName());
        return names[0];
    }

    private void assertProducer(String bindingName, String topic) {
        BindingProperties binding = bindings.getBindings().get(bindingName);
        assertNotNull(binding, bindingName);
        assertEquals(topic, binding.getDestination(), bindingName);
        assertTrue(binding.getProducer().isUseNativeEncoding(), bindingName);
    }

    private void assertConsumer(String bindingName, String topic) {
        BindingProperties binding = bindings.getBindings().get(bindingName);
        assertNotNull(binding, bindingName);
        assertEquals(topic, binding.getDestination(), bindingName);
        assertEquals(GROUP, binding.getGroup(), bindingName);
        assertTrue(binding.getConsumer().isUseNativeDecoding(), bindingName);
        assertFalse(binding.getConsumer().isAutoStartup(), bindingName);
    }
}
