package com.sportygroup.f1betting.adapter.http;

import com.sportygroup.f1betting.application.bet.BetPlacementConflictException;
import com.sportygroup.f1betting.application.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.application.bet.InsufficientFundsException;
import com.sportygroup.f1betting.http.generated.model.ErrorResponse;
import com.sportygroup.f1betting.http.generated.model.ErrorResponseError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(assignableTypes = BetsController.class)
public class BetExceptionHandler {
    @ExceptionHandler(BetResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(BetResourceNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "NotFoundError", exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalidRequest(IllegalArgumentException exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", exception.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> invalidBody(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "ValidationError", "Request body is invalid");
    }

    @ExceptionHandler(BetPlacementConflictException.class)
    public ResponseEntity<ErrorResponse> conflict(BetPlacementConflictException exception) {
        return error(HttpStatus.CONFLICT, "ConflictError", exception.getMessage());
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ErrorResponse> insufficientFunds(InsufficientFundsException exception) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "UnprocessableEntityError", exception.getMessage());
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String name, String message) {
        var detail = new ErrorResponseError(status.value(), name, message, Map.of());
        return ResponseEntity.status(status).body(new ErrorResponse(null, detail));
    }
}
