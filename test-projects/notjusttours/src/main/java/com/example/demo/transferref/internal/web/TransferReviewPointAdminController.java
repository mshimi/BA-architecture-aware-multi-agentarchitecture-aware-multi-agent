package com.example.demo.transferref.internal.web;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.RouteRule;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.TransferReviewPointUseCase;
import com.example.demo.transferref.TransferReviewPointView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for transfer review points ({@code /api/admin/transfer-review-points}; ROLE_ADMIN). Translatable
 * label + icon key + a derived unique slug, plus the {@link RouteRule routes} the point applies to. No
 * supplier and no customer surface.
 *
 * <p>{@code GET /for-route} previews the resolution the review module performs per leg — the active points a
 * transfer running {@code start → target} would be rated on.
 */
@RestController
@RequestMapping("/api/admin/transfer-review-points")
class TransferReviewPointAdminController {

    private final TransferReviewPointUseCase reviewPoints;
    private final TransferRefQueries queries;

    TransferReviewPointAdminController(TransferReviewPointUseCase reviewPoints, TransferRefQueries queries) {
        this.reviewPoints = reviewPoints;
        this.queries = queries;
    }

    /** Search by {@code q} (slug / label), filter by {@code active}, sort + paginate. */
    @GetMapping
    Page<TransferReviewPointView.Detail> list(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "sort", required = false) TransferRefSearch.TransferReviewPoint.Sort sort,
            @RequestParam(value = "dir", defaultValue = "asc") String dir,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchTransferReviewPoints(new TransferRefSearch.TransferReviewPoint(
                query, active, sort, "desc".equalsIgnoreCase(dir), page, size));
    }

    /**
     * Preview the points a leg running {@code start → target} would be rated on (active points only).
     * Both parameters are required: with no one-sided wildcards a half-given route has no meaning, and
     * quietly answering with the general points would look like data rather than a mistake.
     */
    @GetMapping("/for-route")
    List<TransferReviewPointView.Summary> forRoute(@RequestParam("start") LocationType start,
                                                   @RequestParam("target") LocationType target) {
        return queries.transferReviewPointsForRoute(start, target);
    }

    @GetMapping("/{id}")
    TransferReviewPointView.Detail get(@PathVariable UUID id) {
        return queries.transferReviewPoint(id)
                .orElseThrow(() -> new TransferRefException.TransferReviewPointNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @AuthenticationPrincipal Jwt admin) {
        UUID id = reviewPoints.create(new TransferReviewPointUseCase.Create(
                request.label(), request.iconKey(), request.routes(),
                request.sortOrder() == null ? 0 : request.sortOrder(), createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update — one use-case call in one transaction. Every field is optional: an omitted one leaves
     * that facet untouched, a blank {@code iconKey} clears the icon, and an empty {@code routes} list parks
     * the point (it applies nowhere without being deactivated).
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        reviewPoints.update(new TransferReviewPointUseCase.Update(id, request.label(), request.iconKey(),
                request.routes(), request.sortOrder(), request.active()));
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    /**
     * Checked here rather than in {@link RouteRule}'s constructor, which Jackson calls: a throw during
     * deserialization would be an opaque {@code 400 MALFORMED_REQUEST} instead of naming the offending field.
     */
    private static boolean routesAreWellFormed(List<RouteRule> routes) {
        return routes == null || routes.stream().allMatch(rule -> rule != null && rule.isWellFormed());
    }

    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            String iconKey,
            List<RouteRule> routes,
            Integer sortOrder) {

        @AssertTrue(message = "each route rule must set both start and target, or neither (the general rule)")
        boolean isRoutesWellFormed() {
            return routesAreWellFormed(routes);
        }
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            String iconKey,
            List<RouteRule> routes,
            Integer sortOrder,
            Boolean active) {

        @AssertTrue(message = "each route rule must set both start and target, or neither (the general rule)")
        boolean isRoutesWellFormed() {
            return routesAreWellFormed(routes);
        }
    }

    record CreatedResponse(UUID id) {
    }
}
