package com.arcadiaeditions.notifications.consumer.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Source of "now" for createdAt, sentAt and failedAt. Tests on the test profile supply a fixed clock. */
@Configuration
public class ClockConfiguration {

    @Bean
    @Profile("!test")
    public Clock clock() {
        return Clock.systemUTC();
    }
}
