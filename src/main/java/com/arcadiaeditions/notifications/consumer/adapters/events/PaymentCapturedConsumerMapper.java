package com.arcadiaeditions.notifications.consumer.adapters.events;

import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.SendOrderConfirmationInput;
import com.arcadiaeditions.payments.processing.events.avro.PaymentCaptured;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * PaymentCaptured -> SendOrderConfirmationInput. amount, currency, providerReference and capturedAt have no
 * target. Avro strings are CharSequence.
 */
@Mapper
public interface PaymentCapturedConsumerMapper {

    PaymentCapturedConsumerMapper INSTANCE = Mappers.getMapper(PaymentCapturedConsumerMapper.class);

    SendOrderConfirmationInput asSendOrderConfirmationInput(PaymentCaptured event);

    /** Null-safe. PaymentCaptured orderId, customerId and customerEmail are Avro strings. */
    default String map(CharSequence value) {
        return value != null ? value.toString() : null;
    }
}
