package com.arcadiaeditions.notifications.consumer.core.application;

import com.arcadiaeditions.notifications.consumer.asyncapi.provider.*;
import com.arcadiaeditions.notifications.consumer.core.application.mappers.*;
import com.arcadiaeditions.notifications.consumer.core.domain.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.*;
// import com.arcadiaeditions.notifications.consumer.events.avro.*;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service Implementation for managing [Notification].
 */
@Service
@Transactional
@org.jspecify.annotations.NullMarked
public class NotificationsConsumerServiceImpl implements NotificationsConsumerService {

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final NotificationsConsumerServiceMapper notificationsConsumerServiceMapper =
            NotificationsConsumerServiceMapper.INSTANCE;

    private final NotificationRepository notificationRepository;

    private final EventsMapper eventsMapper = EventsMapper.INSTANCE;
    private final NotificationsConsumerEventsProducer eventsProducer;

    private final NotificationDelivery notificationDelivery;

    /** createdAt, sentAt, failedAt. */
    private final Clock clock;

    /**
     * Constructor.
     */
    public NotificationsConsumerServiceImpl(
            NotificationRepository notificationRepository,
            NotificationsConsumerEventsProducer eventsProducer,
            NotificationDelivery notificationDelivery,
            Clock clock) {
        this.notificationRepository = notificationRepository;
        this.eventsProducer = eventsProducer;
        this.notificationDelivery = notificationDelivery;
        this.clock = clock;
    }

    public Notification sendOrderConfirmation(SendOrderConfirmationInput input) {

        log.debug("Request sendOrderConfirmation: {}", input);

        // redelivery (ADR 0002): one Notification per orderId + type, already SENT or FAILED -> no-op
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.ORDER_CONFIRMATION);
        if (existing.isPresent()) {
            return existing.get();
        }

        var createdAt = Instant.now(clock);
        var notification = new Notification()
                .setNotificationId(newNotificationId(createdAt))
                .setCustomerId(input.getCustomerId())
                .setOrderId(input.getOrderId())
                .setType(NotificationType.ORDER_CONFIRMATION)
                .setChannel(NotificationChannel.EMAIL)
                .setRecipient(input.getCustomerEmail())
                .setSubject("Your order " + input.getOrderId() + " is confirmed")
                .setBody("Your order " + input.getOrderId() + " is confirmed and on its way.")
                .setStatus(NotificationStatus.PENDING)
                .setCreatedAt(createdAt);

        var result = notificationDelivery.deliver(new NotificationDelivery.DeliveryRequest(
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getBody()));
        if (!result.sent()) {
            // failed branch: T-20
            throw new UnsupportedOperationException("sendOrderConfirmation failed branch: see T-20");
        }
        notification.setStatus(NotificationStatus.SENT).setSentAt(Instant.now(clock));

        notification = notificationRepository.save(notification);

        // emit events
        var orderConfirmationSent = eventsMapper.asOrderConfirmationSent(notification);
        eventsProducer.onOrderConfirmationSent(
                orderConfirmationSent, new NotificationsConsumerEventsProducer.OrderConfirmationSentHeaders());
        return notification;
    }

    /** UUIDv7 (RFC 9562): 48-bit unix millis from the Clock, then version, then random bits. */
    static String newNotificationId(Instant now) {
        var random = java.util.concurrent.ThreadLocalRandom.current();
        long msb = (now.toEpochMilli() << 16) | 0x7000L | (random.nextLong() & 0x0FFFL);
        long lsb = (random.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb).toString();
    }

    public Notification sendStockUnavailableNotification(SendStockUnavailableNotificationInput input) {

        log.debug("Request sendStockUnavailableNotification: {}", input);

        // redelivery (ADR 0002): one Notification per orderId + type, already SENT or FAILED -> no-op
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.STOCK_UNAVAILABLE);
        if (existing.isPresent()) {
            return existing.get();
        }

        var skus = input.getUnavailableItems().stream()
                .map(StockUnavailableItemInput::getSku)
                .toList();
        var createdAt = Instant.now(clock);
        var notification = new Notification()
                .setNotificationId(newNotificationId(createdAt))
                .setCustomerId(input.getCustomerId())
                .setOrderId(input.getOrderId())
                .setSkus(new ArrayList<>(skus))
                .setType(NotificationType.STOCK_UNAVAILABLE)
                .setChannel(NotificationChannel.EMAIL)
                .setRecipient(input.getCustomerEmail())
                .setSubject("Items unavailable for order " + input.getOrderId())
                .setBody("Your order " + input.getOrderId() + " could not be placed: " + String.join(", ", skus)
                        + (skus.size() == 1 ? " is" : " are") + " no longer available.")
                .setStatus(NotificationStatus.PENDING)
                .setCreatedAt(createdAt);

        var result = notificationDelivery.deliver(new NotificationDelivery.DeliveryRequest(
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getBody()));
        if (!result.sent()) {
            // failed branch: T-20
            throw new UnsupportedOperationException("sendStockUnavailableNotification failed branch: see T-20");
        }
        notification.setStatus(NotificationStatus.SENT).setSentAt(Instant.now(clock));

        notification = notificationRepository.save(notification);

        // emit events
        var stockUnavailableNotificationSent = eventsMapper.asStockUnavailableNotificationSent(notification);
        eventsProducer.onStockUnavailableNotificationSent(
                stockUnavailableNotificationSent,
                new NotificationsConsumerEventsProducer.StockUnavailableNotificationSentHeaders());
        return notification;
    }

    public Notification sendOrderCancelledNotification(SendOrderCancelledNotificationInput input) {

        log.debug("Request sendOrderCancelledNotification: {}", input);

        // redelivery (ADR 0002): one Notification per orderId + type, already SENT or FAILED -> no-op
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.ORDER_CANCELLED);
        if (existing.isPresent()) {
            return existing.get();
        }

        var body = "Your order " + input.getOrderId() + " was cancelled: " + input.getReason()
                + ". No payment was captured"
                + ("PAYMENT_VOID_FAILED".equals(input.getReason())
                        ? ", but the hold may still show on your statement until it is released."
                        : ".");
        var createdAt = Instant.now(clock);
        var notification = new Notification()
                .setNotificationId(newNotificationId(createdAt))
                .setCustomerId(input.getCustomerId())
                .setOrderId(input.getOrderId())
                .setType(NotificationType.ORDER_CANCELLED)
                .setChannel(NotificationChannel.EMAIL)
                .setRecipient(input.getCustomerEmail())
                .setSubject("Your order " + input.getOrderId() + " was cancelled")
                .setBody(body)
                .setStatus(NotificationStatus.PENDING)
                .setCreatedAt(createdAt);

        if (!deliver(notification)) {
            // failed branch: T-20
            throw new UnsupportedOperationException("sendOrderCancelledNotification failed branch: see T-20");
        }
        notification.setStatus(NotificationStatus.SENT).setSentAt(Instant.now(clock));

        notification = notificationRepository.save(notification);

        // emit events
        var orderCancelledNotificationSent =
                eventsMapper.asOrderCancelledNotificationSent(notification, input.getReason());
        eventsProducer.onOrderCancelledNotificationSent(
                orderCancelledNotificationSent,
                new NotificationsConsumerEventsProducer.OrderCancelledNotificationSentHeaders());
        return notification;
    }

    private boolean deliver(Notification notification) {
        return notificationDelivery
                .deliver(new NotificationDelivery.DeliveryRequest(
                        notification.getChannel(),
                        notification.getRecipient(),
                        notification.getSubject(),
                        notification.getBody()))
                .sent();
    }
}
