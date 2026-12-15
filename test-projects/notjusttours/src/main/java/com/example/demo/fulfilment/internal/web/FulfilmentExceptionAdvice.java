package com.example.demo.fulfilment.internal.web;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.RideException;
import com.example.demo.fulfilment.TripException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps the module's three failure roots onto the statuses the storefront branches on — 404 "notFound",
 * 409 "wrongKind", 422 "refused" (see the frontend's {@code customerActions.ts}); anything else stays a
 * generic error there, so nothing here may leak as a 500.
 *
 * <p>The roots are mapped as roots, deliberately: {@link TripException} and {@link RideException} are gate
 * refusals whatever their subtype — the ask was legal, the moment or the state was wrong — and every new
 * guard an action grows lands on 422 without this class hearing about it. Only {@link BookingException}
 * splits, because its subtypes answer differently: the booking is not there (or not yours) versus it is
 * there and the request itself is misaddressed.
 *
 * <p>The exception's simple name travels as the {@code code} and its message as the customer-visible
 * sentence ({@link ApiProblem#of(org.springframework.http.HttpStatusCode, Throwable)}) — the dialogs show
 * the backend's own words on an expected refusal.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise turn these refusals into 500s
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.fulfilment.internal.web")
class FulfilmentExceptionAdvice {

    /** Missing and foreign read alike — the reference cannot be probed for existence. */
    @ExceptionHandler(BookingException.BookingNotFound.class)
    ResponseEntity<ProblemDetail> onNotFound(BookingException.BookingNotFound ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, ex);
    }

    /** A real booking behind the wrong kind's routes — the fix is the other controller, not a retry. */
    @ExceptionHandler(BookingException.WrongKind.class)
    ResponseEntity<ProblemDetail> onWrongKind(BookingException.WrongKind ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, ex);
    }

    /** Every gate refusal: the booking/trip/ride stands somewhere the asked-for act does not start from. */
    @ExceptionHandler({BookingException.class, TripException.class, RideException.class})
    ResponseEntity<ProblemDetail> onRefused(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, ex);
    }
}
