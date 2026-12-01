package com.arcadiaeditions.notifications.consumer.core.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.arcadiaeditions.notifications.consumer.config.*;
import com.arcadiaeditions.notifications.consumer.core.application.mappers.*;
import com.arcadiaeditions.notifications.consumer.core.domain.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.*;
import com.arcadiaeditions.notifications.consumer.core.inbound.dtos.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.*;
import com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Acceptance Test for NotificationsConsumerService.
 */
class NotificationsConsumerServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    NotificationsConsumerServiceImpl notificationsConsumerService = context.notificationsConsumerService();

    NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void sendOrderConfirmationTest() { // TODO: implement this test
    }

    @Test
    void sendStockUnavailableNotificationTest() { // TODO: implement this test
    }

    @Test
    void sendOrderCancelledNotificationTest() { // TODO: implement this test
    }

    /** data.sql header: fixed test "now" 2026-10-14T10:00:00Z, read through the injected Clock. */
    @Test
    void serviceBuiltForTestsUsesTheFixedInstant() {
        var clock = notificationsConsumerService.clock();
        assertSame(TestClock.FIXED, clock);
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), clock.instant());
        assertEquals(ZoneOffset.UTC, clock.getZone());
    }

    /** Spring builds the service on the test profile; that context must supply the same fixed Clock. */
    @Test
    void springTestContextSuppliesTheFixedClock() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().setActiveProfiles("test");
            ctx.register(ClockConfiguration.class, TestClockConfiguration.class);
            ctx.refresh();
            var clock = ctx.getBean(Clock.class);
            assertSame(TestClock.FIXED, clock);
            assertEquals(Instant.parse("2026-10-14T10:00:00Z"), clock.instant());
        }
    }

    @Test
    void mainClockIsSystemUtc() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(ClockConfiguration.class);
            ctx.refresh();
            var clock = ctx.getBean(Clock.class);
            assertEquals(ZoneOffset.UTC, clock.getZone());
            assertNotEquals(Instant.parse("2026-10-14T10:00:00Z"), clock.instant());
        }
    }
}
