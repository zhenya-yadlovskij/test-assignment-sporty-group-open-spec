package com.sportygroup.f1betting.application.catalog;

import com.sportygroup.f1betting.application.provider.F1EventProvider;
import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderSession;
import com.sportygroup.f1betting.adapter.persistence.JdbcEventCatalog;
import com.sportygroup.f1betting.adapter.http.EventsController;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@Testcontainers
class CatalogDiscoveryTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private DriverManagerDataSource dataSource;

    @BeforeEach
    void migrateDatabase() {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        new org.springframework.jdbc.core.JdbcTemplate(dataSource).update(
                "TRUNCATE outcomes, bets, event_participants, events CASCADE");
    }

    @Test
    void providerKeysRemainDistinctAndServiceIdsRemainStableAcrossListings() {
        var north = new CountingProvider(
                session("shared-source-key", "Race", 2024, "Northland", "2024-07-28T15:00:00Z"));
        var south = new CountingProvider(
                session("shared-source-key", "Race", 2024, "Southland", "2024-07-28T15:00:00Z"));
        var northCatalog = catalog("provider-north", north);
        var southCatalog = catalog("provider-south", south);

        var firstNorth = northCatalog.list(new CatalogQuery(null, null, "Northland", 1, 10))
                .events().getFirst().documentId();
        var firstSouth = southCatalog.list(new CatalogQuery(null, null, "Southland", 1, 10))
                .events().getFirst().documentId();
        var secondNorth = northCatalog.list(new CatalogQuery(null, null, "Northland", 1, 10))
                .events().getFirst().documentId();

        assertNotEquals(firstNorth, firstSouth);
        assertEquals(firstNorth, secondNorth);
        assertEquals(1, north.rosterCalls.get());
    }

    @Test
    void combinedFiltersMatchCompleteValuesWithoutCaseSensitivity() {
        var provider = new MultiSessionProvider(List.of(
                session("one", "Sprint Qualifying", 2023, "Belgium", "2023-07-28T16:00:00Z"),
                session("two", "Race", 2023, "Belgium", "2023-07-29T16:00:00Z"),
                session("three", "Sprint Qualifying", 2023, "Austria", "2023-07-30T16:00:00Z"),
                session("four", "Sprint Qualifying Extra", 2023, "Belgium", "2023-07-31T16:00:00Z")));
        var result = catalog("openf1", provider).list(
                new CatalogQuery("sprint qualifying", 2023, "belgium", 1, 10));

        assertEquals(1, result.total());
        assertEquals("one", provider.lastSessionKeyInRoster);
    }

    @Test
    void rosterIsFetchedOnlyForEventsOnTheSelectedPage() {
        var sessions = java.util.stream.IntStream.range(1, 4)
                .mapToObj(index -> session("page-" + index, "Race", 2024, "Belgium",
                        "2024-07-" + (27 + index) + "T16:00:00Z"))
                .toList();
        var provider = new MultiSessionProvider(sessions);

        var result = catalog("openf1", provider).list(new CatalogQuery(null, null, null, 2, 1));

        assertEquals(3, result.total());
        assertEquals(1, provider.rosterCalls.get());
        assertEquals("page-2", provider.lastSessionKeyInRoster);
    }

    @Test
    void confirmedEmptyRosterMarksTheMarketUnavailable() {
        var provider = new MultiSessionProvider(List.of(
                session("empty", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z"))) {
            @Override
            public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                rosterCalls.incrementAndGet();
                return List.of();
            }
        };

        var event = catalog("openf1", provider).list(CatalogQuery.defaults()).events().getFirst();

        assertEquals(BettingState.UNAVAILABLE, event.bettingState());
        assertEquals(List.of(), event.participants());
        assertEquals(List.of(), event.driverMarket());
    }

    @Test
    void openMarketHasUniformAllowedOddsAndAnExpiringBoundQuote() {
        var provider = new MultiSessionProvider(List.of(
                session("quoted", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));
        var result = catalog("openf1", provider, () -> 1).list(CatalogQuery.defaults());
        var event = result.events().getFirst();

        assertEquals(3, event.driverMarket().getFirst().odds());
        assertEquals(Instant.parse("2025-01-01T00:15:00Z"), event.driverMarket().getFirst().expiresAt());
        assertEquals(event.documentId(), event.driverMarket().getFirst().eventDocumentId());
        assertEquals(1, event.driverMarket().getFirst().driverNumber());
        org.junit.jupiter.api.Assertions.assertNotNull(event.driverMarket().getFirst().quoteToken());
        var quotePayload = new String(java.util.Base64.getUrlDecoder().decode(
                event.driverMarket().getFirst().quoteToken().split("\\.")[0]), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(event.documentId() + "|1|3|2025-01-01T00:15:00Z", quotePayload);
    }

    @Test
    void quoteExpiryClaimExactlyMatchesReturnedExpiryAtNanosecondPrecision() {
        var provider = new MultiSessionProvider(List.of(
                session("precise-expiry", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));
        var now = Instant.parse("2025-01-01T00:00:00.123456789Z");
        var discovery = new CatalogDiscovery(provider, "openf1", new JdbcEventCatalog(dataSource),
                Clock.fixed(now, ZoneOffset.UTC), () -> 0,
                "test-secret-that-is-at-least-thirty-two-bytes-long");
        var entry = discovery.list(CatalogQuery.defaults()).events().getFirst().driverMarket().getFirst();
        var encodedPayload = entry.quoteToken().split("\\.")[0];
        var payload = new String(java.util.Base64.getUrlDecoder().decode(encodedPayload),
                java.nio.charset.StandardCharsets.UTF_8);
        var signedExpiry = payload.substring(payload.lastIndexOf('|') + 1);

        assertEquals(entry.expiresAt().toString(), signedExpiry);
    }

    @Test
    void eachListingDrawsFreshOddsForEveryDriverIncludingClosedMarkets() {
        var provider = new MultiSessionProvider(List.of(
                session("fresh", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z"))) {
            @Override
            public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                rosterCalls.incrementAndGet();
                return List.of(new ProviderParticipant(1, "Driver One"),
                        new ProviderParticipant(44, "Driver Two"));
            }
        };
        var values = new java.util.ArrayDeque<>(List.of(0, 1, 2, 0));
        var discovery = catalog("openf1", provider, values::remove);
        var first = discovery.list(CatalogQuery.defaults()).events().getFirst();
        var second = discovery.list(CatalogQuery.defaults()).events().getFirst();

        assertEquals(List.of(2, 3), first.driverMarket().stream().map(CatalogDriverMarket::odds).toList());
        assertEquals(List.of(4, 2), second.driverMarket().stream().map(CatalogDriverMarket::odds).toList());
        assertNotEquals(first.driverMarket().getFirst().quoteToken(), second.driverMarket().getFirst().quoteToken());
    }

    @Test
    void settledMarketStillDrawsOddsButHasNoQuote() {
        var provider = new MultiSessionProvider(List.of(
                session("settled", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));
        var discovery = catalog("openf1", provider, () -> 2);
        var discovered = discovery.list(CatalogQuery.defaults()).events().getFirst();
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        var internalId = jdbc.queryForObject("SELECT id FROM events WHERE document_id = ?",
                java.util.UUID.class, discovered.documentId());
        jdbc.update("""
                INSERT INTO outcomes (event_id, winning_driver_number, won_bet_count, lost_bet_count,
                                      total_payout_cents)
                VALUES (?, 1, 0, 0, 0)
                """, internalId);

        var settled = discovery.list(CatalogQuery.defaults()).events().getFirst();

        assertEquals(BettingState.CLOSED, settled.bettingState());
        assertEquals(4, settled.driverMarket().getFirst().odds());
        assertNull(settled.driverMarket().getFirst().quoteToken());
        assertNull(settled.driverMarket().getFirst().expiresAt());
    }

    @Test
    void generatedEventsApiReturnsStrapiEnvelopeAndStableDocumentId() {
        var provider = new MultiSessionProvider(List.of(
                session("http", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));
        var controller = new EventsController(catalog("openf1", provider, () -> 0), null);

        var response = controller.listEvents(null, null, null, 1, 10).getBody();

        assertEquals(1, response.getData().size());
        assertEquals(1, response.getMeta().getPagination().getPage());
        assertEquals(10, response.getMeta().getPagination().getPageSize());
        assertEquals(1, response.getMeta().getPagination().getTotal());
        assertEquals(2, response.getData().getFirst().getDriverMarket().getFirst().getOdds().getValue());
        assertEquals(Instant.parse("2025-01-01T00:15:00Z"),
                response.getData().getFirst().getDriverMarket().getFirst().getQuote().getExpiresAt().toInstant());
    }

    @Test
    void finishedHistoricalEventWithoutOutcomeRemainsOpen() {
        var provider = new MultiSessionProvider(List.of(
                session("finished", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));

        var event = catalog("openf1", provider).list(CatalogQuery.defaults()).events().getFirst();

        assertEquals(BettingState.OPEN, event.bettingState());
    }

    @Test
    void newlyReportedCancellationRemovesPreviouslyDiscoveredEvent() {
        var mutableSessions = new java.util.ArrayList<>(List.of(
                session("cancel-me", "Race", 2024, "Belgium", "2024-07-28T15:00:00Z")));
        var provider = new MultiSessionProvider(mutableSessions);
        var discovery = catalog("openf1", provider);
        assertEquals(1, discovery.list(CatalogQuery.defaults()).total());
        mutableSessions.set(0, new ProviderSession("cancel-me", "Race", "Race", 2024, "Belgium",
                Instant.parse("2024-07-28T14:00:00Z"), Instant.parse("2024-07-28T15:00:00Z"), true));

        assertEquals(0, discovery.list(CatalogQuery.defaults()).total());
    }

    private CatalogDiscovery catalog(String namespace, F1EventProvider provider) {
        return catalog(namespace, provider, () -> 0);
    }

    private CatalogDiscovery catalog(String namespace, F1EventProvider provider, IntSupplier draws) {
        return new CatalogDiscovery(provider, namespace, new JdbcEventCatalog(dataSource),
                Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC), draws,
                "test-secret-that-is-at-least-thirty-two-bytes-long");
    }

    private static ProviderSession session(
            String key, String type, int year, String country, String end) {
        return new ProviderSession(key, type, type, year, country,
                Instant.parse("2024-07-28T14:00:00Z"), Instant.parse(end), false);
    }

    private static final class CountingProvider implements F1EventProvider {
        private final ProviderSession session;
        final AtomicInteger rosterCalls = new AtomicInteger();

        private CountingProvider(ProviderSession session) {
            this.session = session;
        }

        @Override
        public List<ProviderSession> findSessions() {
            return List.of(session);
        }

        @Override
        public List<ProviderParticipant> findParticipants(String providerSessionKey) {
            rosterCalls.incrementAndGet();
            return List.of(new ProviderParticipant(1, "Driver One"));
        }
    }

    private static class MultiSessionProvider implements F1EventProvider {
        private final List<ProviderSession> sessions;
        final AtomicInteger rosterCalls = new AtomicInteger();
        private String lastSessionKeyInRoster;

        private MultiSessionProvider(List<ProviderSession> sessions) {
            this.sessions = sessions;
        }

        @Override
        public List<ProviderSession> findSessions() {
            return sessions;
        }

        @Override
        public List<ProviderParticipant> findParticipants(String providerSessionKey) {
            rosterCalls.incrementAndGet();
            lastSessionKeyInRoster = providerSessionKey;
            return List.of(new ProviderParticipant(1, "Driver One"));
        }
    }
}
