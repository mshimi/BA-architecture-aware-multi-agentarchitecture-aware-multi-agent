package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a thrown {@link ExcursionRefException} from any excursionref web endpoint: the five not-found variants →
 * {@code 404 NOT_FOUND}, a slug clash → {@code 409 ALREADY_EXISTS}, a reorder that is not a permutation of the
 * list → {@code 422 InvalidReorder}. Replaces the same handlers and local
 * {@code ErrorResponse} record repeated in all five reference-data controllers (CC-2), with the codes each of
 * them already returned.
 *
 * <p>The subtypes are listed explicitly because {@code ExcursionRefException} is a sealed <em>interface</em>
 * whose members extend {@code RuntimeException}, so the interface itself cannot be named in an
 * {@code @ExceptionHandler}. Bean-validation and {@code IllegalArgumentException} are no longer handled here:
 * {@code shared/web}'s advice covers both app-wide, which also gives the info-item endpoints the slug-clash arm
 * they legitimately lacked.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.excursionref.internal.web")
class ExcursionRefExceptionAdvice {

    @ExceptionHandler({
            ExcursionRefException.CategoryNotFound.class,
            ExcursionRefException.TagNotFound.class,
            ExcursionRefException.InfoItemNotFound.class,
            ExcursionRefException.ReviewPointNotFound.class,
            ExcursionRefException.BookingFieldNotFound.class})
    ResponseEntity<ProblemDetail> onNotFound(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(ExcursionRefException.SlugAlreadyExists.class)
    ResponseEntity<ProblemDetail> onConflict(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS", ex.getMessage());
    }

    /** A reorder that is not a permutation of the whole list: the request is well-formed but cannot be applied. */
    @ExceptionHandler(ExcursionRefException.InvalidReorder.class)
    ResponseEntity<ProblemDetail> onInvalidReorder(ExcursionRefException.InvalidReorder ex) {
        return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, ex);
    }

    /**
     * The slug/code pre-check is check-then-act: two concurrent creates of the same name both pass it,
     * and the loser hits the database unique constraint at flush. Every unique constraint in this
     * module IS a slug/code, so the violation maps to the same 409 the pre-check produces — not a 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onDuplicateRace(DataIntegrityViolationException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS",
                "That slug was just taken by a concurrent change — reload and try again.");
    }
}
