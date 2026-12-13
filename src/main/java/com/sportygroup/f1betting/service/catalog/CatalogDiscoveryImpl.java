package com.sportygroup.f1betting.service.catalog;

import com.sportygroup.f1betting.repository.catalog.EventCatalog;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.service.provider.ProviderSession;
import com.sportygroup.f1betting.utils.validator.ProviderSettingsRules;
import com.sportygroup.f1betting.utils.validator.OddsDrawRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.IntSupplier;

/** Discovers provider sessions and assembles paginated markets with signed quotes. */
@Service
public class CatalogDiscoveryImpl implements CatalogDiscovery {
    /** Supplies sessions and rosters when they are not yet stored. */
    private final F1EventProvider provider;
    /** Namespaces provider session identifiers in the catalog. */
    private final String providerNamespace;
    /** Persists sessions and retrieves catalog rows and rosters. */
    private final EventCatalog catalog;
    /** Supplies selection and quote-expiry instants. */
    private final Clock clock;
    /** Supplies bounded draws used to generate odds. */
    private final IntSupplier oddsDraw;
    /** Signs offers for open markets. */
    private final OddsQuoteSigner quoteSigner;

    /** Creates discovery with the configured provider namespace and quote signing secret. */
    public CatalogDiscoveryImpl(
            F1EventProvider provider,
            @Value("${f1.provider.namespace:openf1}") String providerNamespace,
            EventCatalog catalog,
            Clock clock,
            IntSupplier oddsDraw,
            @Value("${F1_QUOTES_SIGNING_SECRET}") String quoteSigningSecret) {
        ProviderSettingsRules.requireNamespace(providerNamespace);
        this.provider = provider;
        this.providerNamespace = providerNamespace;
        this.catalog = catalog;
        this.clock = clock;
        this.oddsDraw = oddsDraw;
        this.quoteSigner = new OddsQuoteSigner(quoteSigningSecret);
    }

    /** Refreshes sessions, loads rosters and builds a page of driver markets. */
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
                int draw = OddsDrawRules.requireValid(oddsDraw.getAsInt());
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
