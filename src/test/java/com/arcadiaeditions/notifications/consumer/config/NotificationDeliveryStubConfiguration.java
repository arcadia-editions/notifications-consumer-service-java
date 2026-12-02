package com.arcadiaeditions.notifications.consumer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Stub of the delivery port for Spring tests on the {@code test} profile.
 */
@Configuration
@Profile("test")
public class NotificationDeliveryStubConfiguration {

    @Bean
    public NotificationDeliveryStub notificationDelivery() {
        return new NotificationDeliveryStub();
    }
}
