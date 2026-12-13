package com.sportygroup.f1betting.controller.events;

import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.exceptions.outcome.OutcomeConflictException;
import com.sportygroup.f1betting.dto.generated.ErrorResponse;
import com.sportygroup.f1betting.dto.generated.ErrorResponseError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Translates outcome recording failures into the API's error envelope. */
@RestControllerAdvice(assignableTypes = EventsController.class)
public class OutcomeExceptionHandler {
    /** Maps a missing event or participant to HTTP 404. */
    @ExceptionHandler(BetResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(BetResourceNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "NotFoundError", exception.getMessage());
    }

    /** Maps conflicting outcome state to HTTP 409. */
    @ExceptionHandler(OutcomeConflictException.class)
    public ResponseEntity<ErrorResponse> conflict(OutcomeConflictException exception) {
        return error(HttpStatus.CONFLICT, "ConflictError", exception.getMessage());
    }

    /** Maps invalid outcome input to HTTP 400. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalidRequest(IllegalArgumentException exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", exception.getMessage());
    }

    /** Builds a status-specific error response with an empty details map. */
    private ResponseEntity<ErrorResponse> error(HttpStatus status, String name, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(null,
                new ErrorResponseError(status.value(), name, message, Map.of())));
    }
}
