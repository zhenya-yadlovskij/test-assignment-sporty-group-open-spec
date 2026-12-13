package com.sportygroup.f1betting.controller.events;

import com.sportygroup.f1betting.exceptions.provider.ProviderFailureException;
import com.sportygroup.f1betting.exceptions.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.dto.generated.ErrorResponse;
import com.sportygroup.f1betting.dto.generated.ErrorResponseError;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Translates catalog validation and provider failures into API errors. */
@RestControllerAdvice(assignableTypes = EventsController.class)
public class CatalogExceptionHandler {
    /** Maps recognized pagination and year violations to HTTP 400. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> invalidQuery(ConstraintViolationException exception) {
        boolean invalidPage = exception.getConstraintViolations().stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("listEvents.paginationPage"));
        boolean invalidPageSize = exception.getConstraintViolations().stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("listEvents.paginationPageSize"));
        boolean nonPositiveYear = exception.getConstraintViolations().stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("listEvents.filtersYear$eq")
                        && violation.getInvalidValue() instanceof Integer year && year < 1);
        if (!invalidPage && !invalidPageSize && !nonPositiveYear) {
            throw exception;
        }
        var message = invalidPage ? "page must be at least 1"
                : invalidPageSize ? "pageSize must be between 1 and 20" : "year must be positive";
        var error = new ErrorResponseError(400, "ValidationError", message, Map.of());
        return ResponseEntity.badRequest().body(new ErrorResponse(null, error));
    }

    /** Maps provider failures and exhausted request budgets to retryable HTTP 503 responses. */
    @ExceptionHandler({ProviderFailureException.class, ProviderRequestBudgetExceededException.class})
    public ResponseEntity<ErrorResponse> providerUnavailable(RuntimeException exception) {
        var error = new ErrorResponseError(HttpStatus.SERVICE_UNAVAILABLE.value(),
                "ServiceUnavailableError", "Required provider data is temporarily unavailable",
                Map.of("retryable", true));
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ErrorResponse(null, error));
    }
}
