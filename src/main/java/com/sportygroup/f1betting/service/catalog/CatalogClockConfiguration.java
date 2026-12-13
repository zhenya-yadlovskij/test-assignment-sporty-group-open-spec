package com.sportygroup.f1betting.service.catalog;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.security.SecureRandom;
import java.util.function.IntSupplier;

/** Supplies time and random odds draws for catalog discovery. */
@Configuration
public class CatalogClockConfiguration {
    /** Uses UTC system time for market availability and quote expiry. */
    @Bean
    Clock catalogClock() {
        return Clock.systemUTC();
    }

    /** Supplies a uniformly selected integer from zero through two for odds generation. */
    @Bean
    IntSupplier oddsDraw() {
        var random = new SecureRandom();
        return () -> random.nextInt(3);
    }
}
