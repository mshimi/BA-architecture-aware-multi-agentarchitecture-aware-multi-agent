package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a thrown {@link CommercialsException} from any catalog web endpoint to an HTTP status: an unknown
 * excursion or a missing sub-entity (schedule, …) → {@code 404}, every other commercials failure (invalid price
 * rule / schedule / offer / config) → {@code 400}. The commercials-side counterpart of
 * {@link ExcursionExceptionAdvice}; scoped to this module's web package.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.catalog.internal.web")
class CommercialsExceptionAdvice {

    @ExceptionHandler(CommercialsException.class)
    ResponseEntity<ProblemDetail> onCommercialsError(CommercialsException ex) {
        HttpStatus status = switch (ex) {
            case CommercialsException.CommercialsNotFound ignored -> HttpStatus.NOT_FOUND;
            case CommercialsException.ScheduleNotFound ignored -> HttpStatus.NOT_FOUND;
            case CommercialsException.StopSaleNotFound ignored -> HttpStatus.NOT_FOUND;
            case CommercialsException.PriceRuleNotFound ignored -> HttpStatus.NOT_FOUND;
            case CommercialsException.OfferNotFound ignored -> HttpStatus.NOT_FOUND;
            case CommercialsException.ReplaceTargetRetired ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ApiProblem.response(status, ex);
    }
}
