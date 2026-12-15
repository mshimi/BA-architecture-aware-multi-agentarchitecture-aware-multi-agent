package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.ReviewPointUseCase;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.internal.application.ExcursionRefPatches;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for review points ({@code /api/admin/review-points}; ROLE_ADMIN). Translatable label + icon
 * key + derived unique slug; no image. The list returns {@link ReviewPointView.Summary}s; {@code GET /{id}?
 * view=summary|detail} returns the summary or the full {@link ReviewPointView.Detail} (default detail).
 */
@RestController
@RequestMapping("/api/admin/review-points")
class ReviewPointAdminController {

    private final ReviewPointUseCase reviewPoints;
    private final ExcursionRefQueries queries;
    private final ExcursionRefPatches patches;

    ReviewPointAdminController(ReviewPointUseCase reviewPoints, ExcursionRefQueries queries,
                               ExcursionRefPatches patches) {
        this.reviewPoints = reviewPoints;
        this.queries = queries;
        this.patches = patches;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<ReviewPointView> list(@RequestParam(value = "q", required = false) String query,
                               @RequestParam(value = "active", required = false) Boolean active,
                               @RequestParam(value = "sort", required = false) ExcursionRefSearch.ReviewPoint.Sort sort,
                               @RequestParam(value = "dir", defaultValue = "asc") String dir,
                               @RequestParam(value = "view", defaultValue = "summary") String view,
                               @RequestParam(value = "page", defaultValue = "0") int page,
                               @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchReviewPoints(
                new ExcursionRefSearch.ReviewPoint(query, active, sort, ListParams.desc(dir), page, size),
                ListParams.detailed(view));
    }

    /**
     * The whole list — active and inactive — in canonical order, unpaged: what the console's Arrange view edits.
     * Declared as a literal segment so it never reads as {@code /{id}}.
     */
    @GetMapping("/order")
    List<ReviewPointView.Detail> order() {
        return queries.reviewPointDetails();
    }

    /**
     * Re-sequence the whole list in one transaction: {@code ids} is a permutation of every review point, first =
     * position 0. 422 {@code InvalidReorder} when it is not.
     */
    @PutMapping("/order")
    ResponseEntity<Void> reorder(@Valid @RequestBody ReorderRequest request) {
        reviewPoints.reorder(new ReviewPointUseCase.Reorder(request.ids()));
        return ResponseEntity.noContent().build();
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    ReviewPointView get(@PathVariable UUID id,
                        @RequestParam(value = "view", defaultValue = "detail") String view) {
        return ListParams.summary(view)
                ? queries.reviewPointSummary(id).orElseThrow(() -> new ExcursionRefException.ReviewPointNotFound(id))
                : queries.reviewPoint(id).orElseThrow(() -> new ExcursionRefException.ReviewPointNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = reviewPoints.create(new ReviewPointUseCase.Create(
                request.label(), request.iconKey(), request.sortOrder(), createdBy(admin))); // null = append at end
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Update the label (and optionally the icon) when {@code label} is present, and/or change the active
     * state. PATCH semantics for the icon: omitted ({@code null}) keeps the current icon; send {@code ""}
     * to clear it explicitly. The supplied groups are applied atomically in one transaction (W5).
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        patches.patchReviewPoint(id, request.label(), request.iconKey(), request.active(), request.sortOrder());
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    // @TranslationLength budgets the serialized {lang: text} map into the varchar(4000) column (W8).
    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> label,
            String iconKey,
            Integer sortOrder) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> label,
            String iconKey,
            Boolean active,
            Integer sortOrder) {
    }

    record CreatedResponse(UUID id) {
    }

    /** The full new order — every review point, first = position 0. */
    record ReorderRequest(@NotNull(message = "ids is required") List<@NotNull UUID> ids) {
    }
}
