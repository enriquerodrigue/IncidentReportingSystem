package com.incidents.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Code asks this Clock for "now" instead of calling LocalDateTime.now() directly,
 * so tests can swap in a fixed or advanced clock (e.g. to check that reset links expire).
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
