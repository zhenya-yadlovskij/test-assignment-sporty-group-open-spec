package com.sportygroup.f1betting.adapter.http;

import com.sportygroup.f1betting.application.provider.ProviderFailureException;
import com.sportygroup.f1betting.application.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.http.generated.model.ErrorResponse;
import com.sportygroup.f1betting.http.generated.model.ErrorResponseError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(assignableTypes = EventsController.class)
public class CatalogExceptionHandler {
    @ExceptionHandler({ProviderFailureException.class, ProviderRequestBudgetExceededException.class})
    public ResponseEntity<ErrorResponse> providerUnavailable(RuntimeException exception) {
        var error = new ErrorResponseError(HttpStatus.SERVICE_UNAVAILABLE.value(),
                "ServiceUnavailableError", "Required provider data is temporarily unavailable",
                Map.of("retryable", true));
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ErrorResponse(null, error));
    }
}
