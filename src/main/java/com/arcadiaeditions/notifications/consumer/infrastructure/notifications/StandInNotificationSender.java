package com.arcadiaeditions.notifications.consumer.infrastructure.notifications;

import com.arcadiaeditions.notifications.consumer.core.outbound.NotificationDelivery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Deterministic stand-in for the e-mail provider (ADR 0002, data.sql A-11). Logs the message and answers sent. A
 * recipient ending in {@code @fail.invalid} answers failed with {@code mailbox_unavailable}.
 *
 * <p>Spring bean only outside the test profile, so Spring tests keep {@code NotificationDeliveryStub}.
 */
@Component
@Profile("!test")
public class StandInNotificationSender implements NotificationDelivery {

    /** Recipient suffix that the stand-in fails (A-11). */
    public static final String FAILING_DOMAIN = "@fail.invalid";

    /** The only failure code (A-07). */
    public static final String MAILBOX_UNAVAILABLE = "mailbox_unavailable";

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Override
    public DeliveryResult deliver(DeliveryRequest request) {
        if (request.recipient().endsWith(FAILING_DOMAIN)) {
            log.info("Stand-in e-mail failed ({}): {}", MAILBOX_UNAVAILABLE, request);
            return DeliveryResult.ofFailed(MAILBOX_UNAVAILABLE);
        }
        log.info("Stand-in e-mail sent: {}", request);
        return DeliveryResult.ofSent();
    }
}
