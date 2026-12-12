package com.sportygroup.f1betting.application.catalog;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.security.SecureRandom;
import java.util.function.IntSupplier;

@Configuration
public class CatalogClockConfiguration {
    @Bean
    Clock catalogClock() {
        return Clock.systemUTC();
    }

    @Bean
    IntSupplier oddsDraw() {
        var random = new SecureRandom();
        return () -> random.nextInt(3);
    }
}
