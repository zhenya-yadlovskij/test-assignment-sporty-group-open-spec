package com.sportygroup.f1betting.controller.configuration;

import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures Jackson support needed by generated API models. */
@Configuration
public class GeneratedApiJacksonConfiguration {
    /** Registers the module that handles generated nullable properties. */
    @Bean
    JsonNullableModule jsonNullableModule() {
        return new JsonNullableModule();
    }
}
