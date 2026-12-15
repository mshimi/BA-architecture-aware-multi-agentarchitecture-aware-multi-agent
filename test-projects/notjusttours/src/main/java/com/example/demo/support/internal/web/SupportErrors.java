package com.example.demo.support.internal.web;

import com.example.demo.shared.web.ApiProblem;
import com.example.demo.support.internal.domain.SupportException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps {@link SupportException} to HTTP for the support controllers: not-found → 404, closed → 409, else → 400.
 *
 * <p>The body used to be a one-off {@code {"error": "..."}} — the only such shape in the app. It is now the
 * shared {@link ApiProblem}, so the message moved from {@code error} to {@code message}/{@code detail} and the
 * exception's name arrives as {@code code}. Recorded in {@code API-CHANGES-FOR-FRONTEND.md}.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {CustomerSupportController.class, AdminSupportController.class})
class SupportErrors {

    @ExceptionHandler(SupportException.class)
    ResponseEntity<ProblemDetail> onSupportException(SupportException exception) {
        HttpStatus status = switch (exception) {
            case SupportException.TicketNotFound ignored -> HttpStatus.NOT_FOUND;
            case SupportException.TicketClosed ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ApiProblem.response(status, exception);
    }
}
