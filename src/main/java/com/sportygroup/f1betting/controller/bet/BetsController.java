package com.sportygroup.f1betting.controller.bet;

import com.sportygroup.f1betting.service.bet.BetPlacementRequest;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.domain.EurAmount;
import com.sportygroup.f1betting.controller.api.BetsApi;
import com.sportygroup.f1betting.dto.generated.BetConfirmation;
import com.sportygroup.f1betting.dto.generated.PlaceBet201Response;
import com.sportygroup.f1betting.dto.generated.PlaceBetRequest;
import com.sportygroup.f1betting.utils.validator.RequestEnvelopeRules;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Adapts the generated bet placement API to the placement service. */
@RestController
@RequiredArgsConstructor
public class BetsController implements BetsApi {
    /** Places validated requests and returns confirmations. */
    private final BetPlacementService bets;

    /** Converts a request envelope to a placement and returns its created confirmation. */
    @Override
    public ResponseEntity<PlaceBet201Response> placeBet(
            String idempotencyKey, PlaceBetRequest placeBetRequest) {
        var data = RequestEnvelopeRules.requireBetData(
                placeBetRequest == null ? null : placeBetRequest.getData());
        var request = new BetPlacementRequest(
                UUID.fromString(data.getUserId()),
                UUID.fromString(data.getEventDocumentId()),
                data.getDriverNumber(),
                data.getStakeEur(),
                data.getQuoteToken());
        var result = bets.place(request, idempotencyKey);
        var confirmation = new BetConfirmation(result.documentId().toString(),
                BetConfirmation.AcceptedOddsEnum.fromValue(result.acceptedOdds()),
                BetConfirmation.StatusEnum.PENDING,
                EurAmount.formatCents(result.balanceAfterCents()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new PlaceBet201Response(confirmation, Map.of()));
    }
}
