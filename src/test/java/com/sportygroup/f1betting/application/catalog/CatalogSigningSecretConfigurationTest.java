package com.sportygroup.f1betting.application.catalog;

import com.sportygroup.f1betting.application.provider.F1EventProvider;
import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderSession;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class CatalogSigningSecretConfigurationTest {
    private static final String SECRET = "a-properly-long-test-quote-signing-secret";

    @Test
    void applicationConsumesTheDocumentedEnvironmentVariable() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "deployment-environment", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
        context.register(CatalogDiscovery.class, Dependencies.class);

        context.refresh();

        assertNotNull(context.getBean(CatalogDiscovery.class));
        context.close();
    }

    @Configuration
    static class Dependencies {
        @Bean
        F1EventProvider provider() {
            return new F1EventProvider() {
                @Override
                public List<ProviderSession> findSessions() {
                    return List.of();
                }

                @Override
                public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                    return List.of();
                }
            };
        }

        @Bean
        EventCatalog eventCatalog() {
            return new EventCatalog() {
                @Override
                public void discover(String providerNamespace, ProviderSession session) {
                }

                @Override
                public CatalogSelection select(CatalogQuery query, java.time.Instant asOf) {
                    return new CatalogSelection(List.of(), 0);
                }

                @Override
                public Optional<List<ProviderParticipant>> findRoster(java.util.UUID eventId) {
                    return Optional.empty();
                }

                @Override
                public List<ProviderParticipant> persistRosterIfAbsent(
                        java.util.UUID eventId, List<ProviderParticipant> participants) {
                    return participants;
                }

                @Override
                public boolean hasOutcome(java.util.UUID eventId) {
                    return false;
                }
            };
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        IntSupplier oddsDraw() {
            return () -> 0;
        }
    }
}
