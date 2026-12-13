package com.sportygroup.f1betting.controller.bet;

import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;
import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.exceptions.bet.InsufficientFundsException;
import com.sportygroup.f1betting.dto.generated.ErrorResponse;
import com.sportygroup.f1betting.dto.generated.ErrorResponseError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Translates bet placement failures into the API's error envelope. */
@RestControllerAdvice(assignableTypes = BetsController.class)
public class BetExceptionHandler {
    /** Maps missing betting resources to HTTP 404. */
    @ExceptionHandler(BetResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(BetResourceNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "NotFoundError", exception.getMessage());
    }

    /** Maps invalid placement input to HTTP 400. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalidRequest(IllegalArgumentException exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", exception.getMessage());
    }

    /** Maps unreadable or invalid request bodies to HTTP 400. */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> invalidBody(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", "Request body is invalid");
    }

    /** Maps conflicting placement requests to HTTP 409. */
    @ExceptionHandler(BetPlacementConflictException.class)
    public ResponseEntity<ErrorResponse> conflict(BetPlacementConflictException exception) {
        return error(HttpStatus.CONFLICT, "ConflictError", exception.getMessage());
    }

    /** Maps insufficient balance to HTTP 422. */
    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ErrorResponse> insufficientFunds(InsufficientFundsException exception) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "UnprocessableEntityError", exception.getMessage());
    }

    /** Builds a status-specific error response with an empty details map. */
    private ResponseEntity<ErrorResponse> error(HttpStatus status, String name, String message) {
        var detail = new ErrorResponseError(status.value(), name, message, Map.of());
        return ResponseEntity.status(status).body(new ErrorResponse(null, detail));
    }
}
