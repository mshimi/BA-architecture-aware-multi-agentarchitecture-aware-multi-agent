package com.example.demo.geography.internal.web;

import com.example.demo.geography.GeographyException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a thrown {@link GeographyException} from any geography web endpoint: the five not-found variants →
 * {@code 404 NOT_FOUND}, the two already-exists variants → {@code 409 ALREADY_EXISTS} (W6). Replaces the same
 * four handlers and local {@code ErrorResponse} record repeated in all six admin controllers.
 *
 * <p>Two defects the per-controller copies had, closed by having one mapping:
 * <ul>
 *   <li>{@code IsoCodeAlreadyExists} was mapped only in {@code CountryAdminController}, so the same failure
 *       from any other endpoint touching countries would have been a 500;</li>
 *   <li>{@code CountryNotFound} answered {@code COUNTRY_NOT_FOUND} from that one controller and
 *       {@code NOT_FOUND} from its siblings — the divergence the finding names. It is {@code NOT_FOUND}
 *       everywhere now, recorded in {@code API-CHANGES-FOR-FRONTEND.md}.</li>
 * </ul>
 *
 * <p>The subtypes are listed explicitly because {@code GeographyException} is a sealed <em>interface</em> whose
 * members extend {@code RuntimeException} — the interface itself is not a {@code Throwable} and cannot be named
 * in an {@code @ExceptionHandler}. Bean-validation and {@code IllegalArgumentException} are no longer handled
 * here at all: {@code shared/web}'s advice covers both app-wide.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.geography.internal.web")
class GeographyExceptionAdvice {

    @ExceptionHandler({
            GeographyException.CountryNotFound.class,
            GeographyException.CityNotFound.class,
            GeographyException.AreaNotFound.class,
            GeographyException.LocationNotFound.class,
            GeographyException.SiteNotFound.class,
            GeographyException.PlaceRefUnknown.class})
    ResponseEntity<ProblemDetail> onNotFound(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler({
            GeographyException.SlugAlreadyExists.class,
            GeographyException.IsoCodeAlreadyExists.class})
    ResponseEntity<ProblemDetail> onConflict(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS", ex.getMessage());
    }

    /**
     * A state conflict, not bad input: the request itself is well-formed, but the city (a pre-refactor
     * row) has no polygon yet, so nothing can be placed inside it until an admin draws one.
     */
    @ExceptionHandler(GeographyException.CityPolygonMissing.class)
    ResponseEntity<ProblemDetail> onCityPolygonMissing(GeographyException.CityPolygonMissing ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CITY_POLYGON_MISSING", ex.getMessage());
    }

    /**
     * The handlers' uniqueness checks are exists-then-save; the loser of a concurrent create hits the DB
     * unique constraint at flush. Every unique constraint in this module is a slug or the country ISO code,
     * so the violation maps to the same 409 the pre-checks produce — not a 500 (A1).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onDuplicateRace(DataIntegrityViolationException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS",
                "An identical row was just created by a concurrent change — reload and try again.");
    }
}
