package com.arcadiaeditions.notifications.consumer.config;

import com.arcadiaeditions.notifications.consumer.core.outbound.NotificationDelivery;
import java.util.List;

/**
 * Deterministic in-memory {@link NotificationDelivery}: answers sent unless a test makes it fail, and records every
 * request.
 */
public class NotificationDeliveryStub implements NotificationDelivery {

    private final List<DeliveryRequest> requests = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile String failureReason;

    @Override
    public DeliveryResult deliver(DeliveryRequest request) {
        requests.add(request);
        return failureReason == null ? DeliveryResult.ofSent() : DeliveryResult.ofFailed(failureReason);
    }

    /** Next and following deliveries answer failed with this reason. */
    public void failWith(String reason) {
        this.failureReason = reason;
    }

    /** Back to answering sent. */
    public void succeed() {
        this.failureReason = null;
    }

    public List<DeliveryRequest> requests() {
        return List.copyOf(requests);
    }

    public void reset() {
        requests.clear();
        failureReason = null;
    }
}
