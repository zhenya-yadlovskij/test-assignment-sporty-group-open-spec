package com.sportygroup.f1betting.adapter.http;

import com.sportygroup.f1betting.application.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.application.catalog.CatalogEvent;
import com.sportygroup.f1betting.application.catalog.CatalogQuery;
import com.sportygroup.f1betting.application.outcome.OutcomeService;
import com.sportygroup.f1betting.domain.EurAmount;
import com.sportygroup.f1betting.http.generated.api.EventsApi;
import com.sportygroup.f1betting.http.generated.model.DriverMarketEntry;
import com.sportygroup.f1betting.http.generated.model.Event;
import com.sportygroup.f1betting.http.generated.model.ListEvents200Response;
import com.sportygroup.f1betting.http.generated.model.ListEvents200ResponseMeta;
import com.sportygroup.f1betting.http.generated.model.OddsQuote;
import com.sportygroup.f1betting.http.generated.model.Pagination;
import com.sportygroup.f1betting.http.generated.model.RecordOutcome200Response;
import com.sportygroup.f1betting.http.generated.model.RecordOutcomeRequest;
import com.sportygroup.f1betting.http.generated.model.SettlementResult;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneOffset;

@RestController
public class EventsController implements EventsApi {
    private final CatalogDiscovery catalog;
    private final OutcomeService outcomes;

    public EventsController(CatalogDiscovery catalog, OutcomeService outcomes) {
        this.catalog = catalog;
        this.outcomes = outcomes;
    }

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

    @Override
    public ResponseEntity<RecordOutcome200Response> recordOutcome(
            String documentId, RecordOutcomeRequest recordOutcomeRequest) {
        if (recordOutcomeRequest == null || recordOutcomeRequest.getData() == null
                || recordOutcomeRequest.getData().getWinningDriverNumber() == null) {
            throw new IllegalArgumentException("Winning driver number is required");
        }
        var result = outcomes.record(java.util.UUID.fromString(documentId),
                recordOutcomeRequest.getData().getWinningDriverNumber());
        var body = new SettlementResult(result.eventDocumentId().toString(),
                result.winningDriverNumber(), result.wonBets(), result.lostBets(),
                EurAmount.formatCents(result.totalPayoutCents()));
        return ResponseEntity.ok(new RecordOutcome200Response(body, java.util.Map.of()));
    }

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
