package com.sportygroup.f1betting.service.catalog;

import com.sportygroup.f1betting.repository.catalog.EventCatalog;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.service.provider.ProviderSession;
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

/** Tests Spring configuration of the catalog quote signing secret. */
class CatalogSigningSecretConfigurationTest {
    /** Valid-length secret provided as a deployment property. */
    private static final String SECRET = "a-properly-long-test-quote-signing-secret";

    /** Catalog discovery starts with the documented signing-secret environment property. */
    @Test
    void applicationConsumesTheDocumentedEnvironmentVariable() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "deployment-environment", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
        context.register(CatalogDiscoveryImpl.class, Dependencies.class);

        context.refresh();

        assertNotNull(context.getBean(CatalogDiscovery.class));
        context.close();
    }

    /** Supplies minimal collaborators for catalog bean construction. */
    @Configuration
    static class Dependencies {
        /** Provides an empty fixture event provider. */
        @Bean
        F1EventProvider provider() {
            return new F1EventProvider() {
                /** Returns no sessions for the configuration fixture. */
                @Override
                public List<ProviderSession> findSessions() {
                    return List.of();
                }

                /** Returns no participants for the configuration fixture. */
                @Override
                public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                    return List.of();
                }
            };
        }

        /** Provides a no-op catalog for bean construction. */
        @Bean
        EventCatalog eventCatalog() {
            return new EventCatalog() {
                /** Ignores discovered sessions in this configuration fixture. */
                @Override
                public void discover(String providerNamespace, ProviderSession session) {
                }

                /** Returns an empty selection for any catalog query. */
                @Override
                public CatalogSelection select(CatalogQuery query, java.time.Instant asOf) {
                    return new CatalogSelection(List.of(), 0);
                }

                /** Reports no stored roster. */
                @Override
                public Optional<List<ProviderParticipant>> findRoster(java.util.UUID eventId) {
                    return Optional.empty();
                }

                /** Returns the supplied roster without persistence. */
                @Override
                public List<ProviderParticipant> persistRosterIfAbsent(
                        java.util.UUID eventId, List<ProviderParticipant> participants) {
                    return participants;
                }

                /** Reports no recorded outcome. */
                @Override
                public boolean hasOutcome(java.util.UUID eventId) {
                    return false;
                }
            };
        }

        /** Supplies a UTC system clock. */
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        /** Supplies a deterministic odds draw. */
        @Bean
        IntSupplier oddsDraw() {
            return () -> 0;
        }
    }
}
