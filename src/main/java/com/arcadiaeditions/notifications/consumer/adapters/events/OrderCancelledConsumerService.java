package com.arcadiaeditions.notifications.consumer.adapters.events;

import com.arcadiaeditions.notifications.consumer.asyncapi.client.IOrderCancelledEventV1ConsumerService;
import com.arcadiaeditions.notifications.consumer.core.inbound.NotificationsConsumerService;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCancelled;
import org.springframework.stereotype.Component;

/**
 * Inbound adapter: order-cancelled-event-v1 -> NotificationsConsumerService.sendOrderCancelledNotification.
 * The generator does not emit adapters for AsyncAPIGenerator interfaces.
 */
@Component
public class OrderCancelledConsumerService implements IOrderCancelledEventV1ConsumerService {

    private final NotificationsConsumerService notificationsConsumerService;

    private final OrderCancelledConsumerMapper mapper = OrderCancelledConsumerMapper.INSTANCE;

    public OrderCancelledConsumerService(NotificationsConsumerService notificationsConsumerService) {
        this.notificationsConsumerService = notificationsConsumerService;
    }

    @Override
    public void onOrderCancelledEventV1(OrderCancelled payload, OrderCancelledHeaders headers) {
        notificationsConsumerService.sendOrderCancelledNotification(
                mapper.asSendOrderCancelledNotificationInput(payload));
    }
}
