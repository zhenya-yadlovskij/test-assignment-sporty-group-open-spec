package com.sportygroup.f1betting.controller.bet;

import com.sportygroup.f1betting.service.bet.BetPlacementRequest;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.domain.EurAmount;
import com.sportygroup.f1betting.http.generated.api.BetsApi;
import com.sportygroup.f1betting.http.generated.model.BetConfirmation;
import com.sportygroup.f1betting.http.generated.model.PlaceBet201Response;
import com.sportygroup.f1betting.http.generated.model.PlaceBetRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class BetsController implements BetsApi {
    private final BetPlacementService bets;

    @Override
    public ResponseEntity<PlaceBet201Response> placeBet(
            String idempotencyKey, PlaceBetRequest placeBetRequest) {
        if (placeBetRequest == null || placeBetRequest.getData() == null) {
            throw new IllegalArgumentException("Bet request data is required");
        }
        var data = placeBetRequest.getData();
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
