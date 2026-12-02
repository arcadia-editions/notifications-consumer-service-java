package com.arcadiaeditions.notifications.consumer.adapters.events;

import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.SendStockUnavailableNotificationInput;
import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.StockUnavailableItemInput;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailable;
import com.arcadiaeditions.orders.checkout.events.avro.StockUnavailableItem;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/** StockUnavailable -> SendStockUnavailableNotificationInput. Avro strings are CharSequence. */
@Mapper
public interface StockUnavailableConsumerMapper {

    StockUnavailableConsumerMapper INSTANCE = Mappers.getMapper(StockUnavailableConsumerMapper.class);

    SendStockUnavailableNotificationInput asSendStockUnavailableNotificationInput(StockUnavailable event);

    StockUnavailableItemInput asStockUnavailableItemInput(StockUnavailableItem item);

    /** Null-safe. */
    default String map(CharSequence value) {
        return value != null ? value.toString() : null;
    }
}
