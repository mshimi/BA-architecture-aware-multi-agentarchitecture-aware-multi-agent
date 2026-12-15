package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.live.RecalculateUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.web.LiveExcursionRequestParams;
import com.example.demo.catalog.internal.web.views.ExcursionViewMapper;
import com.example.demo.catalog.internal.web.views.LiveExcursionView;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.example.demo.shared.web.PageClamp;

/**
 * Admin API for the live-excursions projection ({@code /api/admin/live-excursions}; ROLE_ADMIN). Lists the
 * enriched {@link LiveExcursionView} cards (the whole excursion view + a live-projection block) filtered / sorted /
 * paged, serves the full live detail by slug or by excursion id, and lets an admin recompute an excursion's live
 * projection. The catalog-only {@link LiveExcursionQueries} runs the reads and {@link RecalculateUseCase} the
 * recompute; {@link ExcursionViewMapper} adds the cross-module names and folds in the live block. Query-param
 * handling is shared with the storefront controller via {@link LiveExcursionRequestParams}.
 */
@RestController
@RequestMapping("/api/admin/live-excursions")
class LiveExcursionsAdminController {

    private final LiveExcursionQueries queries;
    private final ExcursionViewMapper mapper;
    private final RecalculateUseCase recalculate;

    LiveExcursionsAdminController(LiveExcursionQueries queries, ExcursionViewMapper mapper,
            RecalculateUseCase recalculate) {
        this.queries = queries;
        this.mapper = mapper;
        this.recalculate = recalculate;
    }

    @GetMapping
    Page<LiveExcursionView> list(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Language titleLanguage,
            @RequestParam(required = false) Set<Language> guideLanguages,
            @RequestParam(required = false) Language contentLanguage,
            @RequestParam(required = false) Set<UUID> categoryIds,
            @RequestParam(required = false) Boolean offersTransfer,
            @RequestParam(required = false) Set<UUID> transferAreaIds,
            @RequestParam(required = false) UUID cityId,
            @RequestParam(required = false) ExcursionType type,
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean hasOffer,
            @RequestParam(required = false) Boolean childrenAllowed,
            @RequestParam(required = false) String dur,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) List<String> sort,

            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var search = LiveExcursionRequestParams.search(title, titleLanguage, guideLanguages, contentLanguage,
                categoryIds, offersTransfer, transferAreaIds, cityId, type, supplierId, minPrice, maxPrice, hasOffer,
                childrenAllowed, dur, date);
        var details = queries.getPaginated(search, LiveExcursionRequestParams.sort(sort), PageRequest.of(PageClamp.page(page), PageClamp.size(size)));
        return mapper.liveSummariesForAdmin(details);
    }

    /** The full live detail by (canonical) slug — the live storefront card plus the whole excursion view. */
    @GetMapping("/{slug}")
    ResponseEntity<LiveExcursionView> detail(@PathVariable String slug) {
        return queries.getBySlug(slug)
                .map(mapper::liveDetailForAdmin)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * The live detail for an {@code excursionId} (the admin excursion page's own id) — its live projection incl. the
     * "from" price — or {@code 404} when the excursion is not currently live.
     */
    @GetMapping("/by-excursion/{excursionId}")
    ResponseEntity<LiveExcursionView> byExcursion(@PathVariable UUID excursionId) {
        return queries.getByExcursionId(excursionId)
                .map(mapper::liveDetailForAdmin)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Recompute the excursion's live projection — refresh its "from" price and sellable dates from the current
     * commercials. Only valid when the excursion is <strong>published AND currently live</strong>; otherwise
     * {@code 409 Conflict}. Returns the refreshed live view, or {@code 204} if the recompute took it off sale (e.g.
     * it became unpriced).
     */
    @PostMapping("/by-excursion/{excursionId}/recompute")
    ResponseEntity<LiveExcursionView> recompute(@PathVariable UUID excursionId) {
        Optional<LiveExcursionDetail> live = queries.getByExcursionId(excursionId);
        if (live.isEmpty() || live.get().excursion().status() != ExcursionStatus.PUBLISHED) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build(); // not published + live → nothing to recompute
        }
        recalculate.execute(new RecalculateUseCase.Command(excursionId));
        return queries.getByExcursionId(excursionId)
                .map(mapper::liveDetailForAdmin)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
