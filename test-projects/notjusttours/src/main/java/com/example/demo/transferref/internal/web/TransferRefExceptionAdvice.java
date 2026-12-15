package com.example.demo.transferref.internal.web;

import com.example.demo.shared.web.ApiProblem;
import com.example.demo.transferref.TransferRefException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a thrown {@link TransferRefException} from any transferref web endpoint: the not-found variants to
 * {@code 404 NOT_FOUND} and a review point's slug clash to {@code 409 ALREADY_EXISTS}. It replaced the
 * identical handler and local {@code ErrorResponse} record the controllers each carried (CC-2).
 * Bean-validation and {@code IllegalArgumentException} are handled app-wide by {@code shared/web}'s advice.
 *
 * <p>The subtypes are listed explicitly: {@code TransferRefException} is a sealed <em>interface</em> whose
 * members extend {@code RuntimeException}, so the interface itself cannot be named in an
 * {@code @ExceptionHandler}.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.transferref.internal.web")
class TransferRefExceptionAdvice {

    @ExceptionHandler({TransferRefException.VehicleNotFound.class, TransferRefException.TransferExtraNotFound.class,
            TransferRefException.TransferReviewPointNotFound.class})
    ResponseEntity<ProblemDetail> onNotFound(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler({TransferRefException.SlugAlreadyExists.class, TransferRefException.DuplicateVehicle.class,
            TransferRefException.DuplicateTransferExtra.class})
    ResponseEntity<ProblemDetail> onConflict(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS", ex.getMessage());
    }

    /**
     * The uniqueness pre-checks (review-point slug, vehicle make/model/category, extra English title — F2)
     * are check-then-act; the loser of a concurrent create hits the matching unique index at flush. Every
     * unique constraint in this module means "duplicate reference row", so the violation maps to the same
     * 409 the pre-checks produce — not a 500 (mirrors excursionref's advice).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onDuplicateRace(DataIntegrityViolationException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS",
                "An identical row was just created by a concurrent change — reload and try again.");
    }
}
