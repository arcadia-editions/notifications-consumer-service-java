package com.arcadiaeditions.notifications.consumer.adapters.events;

import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.SendOrderCancelledNotificationInput;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCancelled;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/** OrderCancelled -> SendOrderCancelledNotificationInput. Avro strings are CharSequence. */
@Mapper
public interface OrderCancelledConsumerMapper {

    OrderCancelledConsumerMapper INSTANCE = Mappers.getMapper(OrderCancelledConsumerMapper.class);

    SendOrderCancelledNotificationInput asSendOrderCancelledNotificationInput(OrderCancelled event);

    /** Null-safe. */
    default String map(CharSequence value) {
        return value != null ? value.toString() : null;
    }
}
