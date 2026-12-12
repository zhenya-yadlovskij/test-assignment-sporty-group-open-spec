package com.sportygroup.f1betting.application.catalog;

import com.sportygroup.f1betting.application.provider.F1EventProvider;
import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.IntSupplier;

@Service
public class CatalogDiscovery {
    private final F1EventProvider provider;
    private final String providerNamespace;
    private final EventCatalog catalog;
    private final Clock clock;
    private final IntSupplier oddsDraw;
    private final OddsQuoteSigner quoteSigner;

    public CatalogDiscovery(
            F1EventProvider provider,
            @Value("${f1.provider.namespace:openf1}") String providerNamespace,
            EventCatalog catalog,
            Clock clock,
            IntSupplier oddsDraw,
            @Value("${F1_QUOTES_SIGNING_SECRET}") String quoteSigningSecret) {
        if (providerNamespace == null || providerNamespace.isBlank()) {
            throw new IllegalArgumentException("Provider namespace must not be blank");
        }
        this.provider = provider;
        this.providerNamespace = providerNamespace;
        this.catalog = catalog;
        this.clock = clock;
        this.oddsDraw = oddsDraw;
        this.quoteSigner = new OddsQuoteSigner(quoteSigningSecret);
    }

    public CatalogPage list(CatalogQuery query) {
        List<ProviderSession> sessions = provider.findSessions();
        sessions.forEach(session -> catalog.discover(providerNamespace, session));

        var selection = catalog.select(query, clock.instant());
        var events = selection.events().stream().map(event -> {
            var storedRoster = catalog.findRoster(event.id());
            List<ProviderParticipant> roster = storedRoster.orElseGet(
                    () -> provider.findParticipants(event.providerSessionKey()));
            if (storedRoster.isEmpty() && !roster.isEmpty()) {
                roster = catalog.persistRosterIfAbsent(event.id(), roster);
            }
            var state = event.hasOutcome()
                    ? BettingState.CLOSED
                    : roster.isEmpty() ? BettingState.UNAVAILABLE : BettingState.OPEN;
            var expiresAt = clock.instant().plus(Duration.ofMinutes(15));
            var market = roster.stream().map(participant -> {
                int draw = oddsDraw.getAsInt();
                if (draw < 0 || draw > 2) {
                    throw new IllegalStateException("Odds draw must be in [0, 3)");
                }
                int odds = draw + 2;
                String quote = state == BettingState.OPEN
                        ? quoteSigner.issue(event.documentId(), participant.number(), odds,
                                expiresAt)
                        : null;
                return new CatalogDriverMarket(participant.number(), participant.fullName(), odds,
                        quote, state == BettingState.OPEN ? expiresAt : null, event.documentId());
            }).toList();
            return new CatalogEvent(event.documentId(), event.sessionName(), event.sessionType(), event.year(),
                    event.country(), event.startsAt(), event.endsAt(), state, roster, market);
        }).toList();
        int pages = selection.total() == 0 ? 0
                : (int) ((selection.total() + query.pageSize() - 1) / query.pageSize());
        return new CatalogPage(events, query.page(), query.pageSize(), pages, selection.total());
    }
}
