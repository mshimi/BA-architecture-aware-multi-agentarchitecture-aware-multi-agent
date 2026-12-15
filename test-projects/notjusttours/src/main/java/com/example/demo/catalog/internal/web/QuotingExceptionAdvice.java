package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingException;
import com.example.demo.catalog.internal.domain.commercials.BookingQuotationException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps thrown quoting-side failures from any catalog web endpoint to an HTTP status, with the reason as a
 * machine-readable {@code code}. An unknown or not-quotable excursion ({@link QuotingException}) → {@code 404}. A
 * booking that cannot be quoted ({@link BookingQuotationException}) maps by reason: a malformed start time →
 * {@code 400}; no departure that day → {@code 404}; a stop-sale / not-yet-released / sold-out departure →
 * {@code 409}; no price or a required transfer with no pickup area → {@code 422}. The quoting-side counterpart of
 * {@code CommercialsExceptionAdvice}; scoped to this module's web package.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.catalog.internal.web")
class QuotingExceptionAdvice {

    @ExceptionHandler(QuotingException.class)
    ResponseEntity<ProblemDetail> onQuotingError(QuotingException ex) {
        HttpStatus status = switch (ex) {
            case QuotingException.ExcursionNotFound ignored -> HttpStatus.NOT_FOUND;
            case QuotingException.NotPublished ignored -> HttpStatus.NOT_FOUND;
        };
        return ApiProblem.response(status, ex);
    }

    @ExceptionHandler(BookingQuotationException.class)
    ResponseEntity<ProblemDetail> onBookingQuotationError(BookingQuotationException ex) {
        HttpStatus status = switch (ex) {
            case BookingQuotationException.InvalidStartTime ignored -> HttpStatus.BAD_REQUEST;
            case BookingQuotationException.DepartureNotOffered ignored -> HttpStatus.NOT_FOUND;
            case BookingQuotationException.StopSaled ignored -> HttpStatus.CONFLICT;
            case BookingQuotationException.WithinReleaseWindow ignored -> HttpStatus.CONFLICT;
            case BookingQuotationException.NoAvailability ignored -> HttpStatus.CONFLICT;
            case BookingQuotationException.NotPriced ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case BookingQuotationException.TransferAreaRequired ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            // Admission gates (audit A2 / C1–C3): the request itself is unprocessable for this product.
            case BookingQuotationException.PartyOutsidePaxRange ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case BookingQuotationException.ChildrenNotAdmitted ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }
}
