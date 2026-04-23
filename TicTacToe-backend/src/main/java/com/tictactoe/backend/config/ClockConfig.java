package com.tictactoe.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Expose a {@link Clock} bean so any service dealing with time can inject it
 * (instead of calling {@code System.currentTimeMillis()} or {@code Instant.now()}
 * directly). This keeps time-dependent code testable.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
