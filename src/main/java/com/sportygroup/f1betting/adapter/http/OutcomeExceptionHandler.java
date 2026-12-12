package com.sportygroup.f1betting.adapter.http;

import com.sportygroup.f1betting.application.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.application.outcome.OutcomeConflictException;
import com.sportygroup.f1betting.http.generated.model.ErrorResponse;
import com.sportygroup.f1betting.http.generated.model.ErrorResponseError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(assignableTypes = EventsController.class)
public class OutcomeExceptionHandler {
    @ExceptionHandler(BetResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(BetResourceNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "NotFoundError", exception.getMessage());
    }

    @ExceptionHandler(OutcomeConflictException.class)
    public ResponseEntity<ErrorResponse> conflict(OutcomeConflictException exception) {
        return error(HttpStatus.CONFLICT, "ConflictError", exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalidRequest(IllegalArgumentException exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", exception.getMessage());
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String name, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(null,
                new ErrorResponseError(status.value(), name, message, Map.of())));
    }
}
