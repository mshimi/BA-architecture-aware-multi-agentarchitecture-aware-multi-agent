package com.example.demo.transfers.internal.web;

import com.example.demo.shared.web.ApiProblem;
import com.example.demo.transfers.TransfersException;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps failures from any {@code transfers} web endpoint to an HTTP status: an unknown supplier transfer →
 * {@code 404}, an already-existing one → {@code 409}; an aggregate invariant violation ({@link IllegalStateException},
 * e.g. a removed trip cannot change state) → {@code 409}; a bad value / reference ({@link IllegalArgumentException})
 * or a failed bean-validation → {@code 400}. Scoped to this module's web package.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.transfers.internal.web")
class TransfersExceptionAdvice {

    @ExceptionHandler(TransfersException.class)
    ResponseEntity<ProblemDetail> onDomain(TransfersException ex) {
        HttpStatus status = switch (ex) {
            case TransfersException.SupplierTransferNotFound ignored -> HttpStatus.NOT_FOUND;
            case TransfersException.SupplierTransferAlreadyExists ignored -> HttpStatus.CONFLICT;
            case TransfersException.InvalidCancellationPolicy ignored -> HttpStatus.BAD_REQUEST;
            case TransfersException.SupplierNotEligible ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case TransfersException.InvalidVehicle ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            // A well-formed UUID that names nothing — semantically wrong rather than malformed.
            case TransfersException.UnknownTransferExtra ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }

    /** An aggregate invariant refusing the change (a removed trip cannot change state) — a conflict, not a bug. */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> onConflict(IllegalStateException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage());
    }

}
