package com.sportygroup.f1betting.controller.events;

import com.sportygroup.f1betting.utils.validator.RequestEnvelopeRules;
import com.sportygroup.f1betting.service.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.service.catalog.CatalogEvent;
import com.sportygroup.f1betting.service.catalog.CatalogQuery;
import com.sportygroup.f1betting.service.outcome.OutcomeService;
import com.sportygroup.f1betting.domain.EurAmount;
import com.sportygroup.f1betting.controller.api.EventsApi;
import com.sportygroup.f1betting.dto.generated.DriverMarketEntry;
import com.sportygroup.f1betting.dto.generated.Event;
import com.sportygroup.f1betting.dto.generated.ListEvents200Response;
import com.sportygroup.f1betting.dto.generated.ListEvents200ResponseMeta;
import com.sportygroup.f1betting.dto.generated.OddsQuote;
import com.sportygroup.f1betting.dto.generated.Pagination;
import com.sportygroup.f1betting.dto.generated.RecordOutcome200Response;
import com.sportygroup.f1betting.dto.generated.RecordOutcomeRequest;
import com.sportygroup.f1betting.dto.generated.SettlementResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneOffset;

/** Adapts generated event and outcome endpoints to their application services. */
@RestController
@RequiredArgsConstructor
public class EventsController implements EventsApi {
    /** Discovers sessions and builds driver markets. */
    private final CatalogDiscovery catalog;
    /** Records winners and settles pending bets. */
    private final OutcomeService outcomes;

    /** Lists matching events with pagination metadata and no-store caching. */
    @Override
    public ResponseEntity<ListEvents200Response> listEvents(
            String sessionType, Integer year, String country, Integer page, Integer pageSize) {
        var result = catalog.list(CatalogQuery.fromRequest(sessionType, year, country, page, pageSize));
        var data = result.events().stream().map(EventsController::event).toList();
        var pagination = new Pagination(result.page(), result.pageSize(), result.pageCount(),
                Math.toIntExact(result.total()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ListEvents200Response(data, new ListEvents200ResponseMeta(pagination)));
    }

    /** Records the requested winner and returns settlement totals. */
    @Override
    public ResponseEntity<RecordOutcome200Response> recordOutcome(
            String documentId, RecordOutcomeRequest recordOutcomeRequest) {
        var winningDriver = RequestEnvelopeRules.requireWinningDriver(
                recordOutcomeRequest == null || recordOutcomeRequest.getData() == null
                        ? null : recordOutcomeRequest.getData().getWinningDriverNumber());
        var result = outcomes.record(java.util.UUID.fromString(documentId),
                winningDriver);
        var body = new SettlementResult(result.eventDocumentId().toString(),
                result.winningDriverNumber(), result.wonBets(), result.lostBets(),
                EurAmount.formatCents(result.totalPayoutCents()));
        return ResponseEntity.ok(new RecordOutcome200Response(body, java.util.Map.of()));
    }

    /** Converts a catalog event and its driver offers to generated API models. */
    private static Event event(CatalogEvent event) {
        var market = event.driverMarket().stream().map(entry -> {
            var result = new DriverMarketEntry(entry.driverNumber(), entry.fullName(),
                    DriverMarketEntry.OddsEnum.fromValue(entry.odds()));
            if (entry.quoteToken() != null) {
                result.setQuote(new OddsQuote(entry.quoteToken(),
                        entry.expiresAt().atOffset(ZoneOffset.UTC)));
            }
            return result;
        }).toList();
        return new Event(event.documentId().toString(), event.sessionName(), event.sessionType(), event.year(),
                event.country(), event.startsAt().atOffset(ZoneOffset.UTC), event.endsAt().atOffset(ZoneOffset.UTC),
                Event.BettingStateEnum.fromValue(event.bettingState().name()), market);
    }
}
