package com.arcadiaeditions.notifications.consumer.core.outbound;

import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.notifications.consumer.config.*;
import com.arcadiaeditions.notifications.consumer.core.domain.NotificationChannel;
import com.arcadiaeditions.notifications.consumer.core.outbound.NotificationDelivery.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class NotificationDeliveryStubTest {

    DeliveryRequest request = new DeliveryRequest(NotificationChannel.EMAIL, "ana@example.com", "Subject", "Body");
    NotificationDeliveryStub stub = new NotificationDeliveryStub();

    @Test
    void answersSentByDefaultAndRecordsTheRequest() {
        var result = stub.deliver(request);
        assertTrue(result.sent());
        assertNull(result.failureReason());
        assertEquals(java.util.List.of(request), stub.requests());
    }

    @Test
    void answersFailedWithTheReasonATestSets() {
        stub.failWith("mailbox_unavailable");
        var result = stub.deliver(request);
        assertFalse(result.sent());
        assertEquals("mailbox_unavailable", result.failureReason());
        assertEquals(1, stub.requests().size());
    }

    @Test
    void succeedAndResetGoBackToSent() {
        stub.failWith("x");
        stub.succeed();
        assertTrue(stub.deliver(request).sent());
        stub.reset();
        assertTrue(stub.requests().isEmpty());
    }

    @Test
    void inMemoryServiceConfigWiresTheStub() {
        var context = new ServicesInMemoryConfig();
        assertNotNull(context.getNotificationDeliveryStub());
    }

    @Test
    void springTestProfileSuppliesTheStubAsThePort() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().setActiveProfiles("test");
            ctx.register(NotificationDeliveryStubConfiguration.class);
            ctx.refresh();
            assertInstanceOf(NotificationDeliveryStub.class, ctx.getBean(NotificationDelivery.class));
        }
    }
}
