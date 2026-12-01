package com.arcadiaeditions.notifications.consumer.infrastructure.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.outbound.NotificationDelivery.DeliveryRequest;
import org.junit.jupiter.api.Test;

/**
 * Stand-in sender (ADR 0002, data.sql A-11). Plain unit test, no Spring: the flow tests keep the T-09 stub.
 *
 * <p>C-12 and C-34 have no notification row (first delivery). Recipients from the task and A-04/A-11; channel EMAIL
 * (A-03); subject and body from the ORDER_CONFIRMATION texts (A-05).
 */
class StandInNotificationSenderTest {

    private final StandInNotificationSender sender = new StandInNotificationSender();

    /** data.sql C-12: customer012@example.com is sent. */
    @Test
    void c12RecipientIsSent() {
        var request = new DeliveryRequest(
                NotificationChannel.EMAIL,
                "customer012@example.com",
                "Your order ORD-012 is confirmed",
                "Your order ORD-012 is confirmed and on its way.");

        var result = sender.deliver(request);

        assertTrue(result.sent());
        assertNull(result.failureReason());
    }

    /** data.sql C-34: customer034@fail.invalid fails with mailbox_unavailable (A-07, A-11). */
    @Test
    void c34RecipientFailsWithMailboxUnavailable() {
        var request = new DeliveryRequest(
                NotificationChannel.EMAIL,
                "customer034@fail.invalid",
                "Your order ORD-034 is confirmed",
                "Your order ORD-034 is confirmed and on its way.");

        var result = sender.deliver(request);

        assertFalse(result.sent());
        assertEquals("mailbox_unavailable", result.failureReason());
    }
}
