package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.shared.web.ApiProblem;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a thrown {@link ExcursionException} from any catalog web endpoint to an HTTP status: an unknown /
 * foreign excursion → {@code 404} (existence is not disclosed for the supplier portal), an unknown custom
 * info line on it → {@code 404} too, a slug clash → {@code 409}, anything else (invalid reference, bad content,
 * etc.) → {@code 400}. Scoped to this module's web
 * package. The register controllers keep their own handler — a registration has no 404 arm — and so still take
 * precedence there; the content controllers used to carry a byte-identical copy of this one and no longer do.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.catalog.internal.web")
class ExcursionExceptionAdvice {

    /** Property carrying the checklist of unmet {@link PublishRequirement}s a blocked publish has to fix. */
    static final String MISSING = "missing";

    @ExceptionHandler(ExcursionException.NotReadyForPublication.class)
    ResponseEntity<ProblemDetail> onNotReady(ExcursionException.NotReadyForPublication ex) {
        List<MissingRequirement> missing = ex.missing().stream()
                .map(r -> new MissingRequirement(r.code(), r.section().name(), r.message()))
                .toList();
        ProblemDetail problem = ApiProblem.of(HttpStatus.CONFLICT, ex);
        problem.setProperty(MISSING, missing);
        return ApiProblem.response(problem);
    }

    @ExceptionHandler(ExcursionException.class)
    ResponseEntity<ProblemDetail> onExcursionError(ExcursionException ex) {
        HttpStatus status = switch (ex) {
            case ExcursionException.ExcursionNotFound ignored -> HttpStatus.NOT_FOUND;
            case ExcursionException.CustomInfoItemNotFound ignored -> HttpStatus.NOT_FOUND;
            case ExcursionException.AdminNoteNotFound ignored -> HttpStatus.NOT_FOUND;
            case ExcursionException.AdminDocumentNotFound ignored -> HttpStatus.NOT_FOUND;
            case ExcursionException.SlugAlreadyExists ignored -> HttpStatus.CONFLICT;
            case ExcursionException.TypeChangeBlockedByBookings ignored -> HttpStatus.CONFLICT;
            case ExcursionException.CurrencyChangeBlockedByBookings ignored -> HttpStatus.CONFLICT;
            // a well-formed arrangement that is not a permutation of the assigned refs — same code as excursionref's
            case ExcursionException.InvalidReorder ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            // well-formed locale, but its translation is incomplete — an editorial rule, not a syntax error
            case ExcursionException.LocaleNotTranslated ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ApiProblem.response(status, ex);
    }

    /**
     * A stale write lost the optimistic-lock race (A3): someone else saved the excursion between this caller's
     * load and save. 409 with a human message — the right move is reload-and-redo, not retry-as-is.
     */
    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> onConcurrentEdit(
            org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONCURRENT_EDIT",
                "Someone else saved this excursion while you were editing — reload and apply your change again.");
    }

    /** One unmet {@link PublishRequirement} in the {@link #MISSING} checklist. */
    record MissingRequirement(String code, String section, String message) {
    }
}
