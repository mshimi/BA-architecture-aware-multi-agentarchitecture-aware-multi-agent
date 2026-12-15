package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.queries.views.LiveExcursionRow;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin's "view as customer" preview ({@code /api/admin/excursions/{id}/storefront-preview}; ROLE_ADMIN —
 * it lives in this package only to reach the package-private {@link StorefrontExcursionMapper}): the exact
 * {@link StorefrontLiveExcursionView} the storefront detail page renders, for an excursion in <em>any</em>
 * publication state. A published + live excursion previews with its real projection (prices, social proof);
 * an unpublished one gets a placeholder live block (no price, zero counters) — the content sections are what
 * the reviewer needs to check before approving. Customers can never reach this: the public detail read stays
 * gated on the live projection.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/storefront-preview")
class ExcursionStorefrontPreviewController {

    private final ExcursionQueries excursions;
    private final LiveExcursionQueries live;
    private final StorefrontExcursionMapper mapper;

    ExcursionStorefrontPreviewController(ExcursionQueries excursions, LiveExcursionQueries live,
            StorefrontExcursionMapper mapper) {
        this.excursions = excursions;
        this.live = live;
        this.mapper = mapper;
    }

    @GetMapping
    ResponseEntity<StorefrontLiveExcursionView> preview(@PathVariable UUID id,
            @SelectedCurrency Currency currency) {
        LiveExcursionDetail detail = live.getByExcursionId(id)
                .orElseGet(() -> excursions.byId(id)
                        .map(row -> new LiveExcursionDetail(row, placeholder(row)))
                        .orElse(null));
        if (detail == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(mapper.liveDetail(detail, currency, Set.of()));
    }

    /** A price-less, zero-counter live block for an excursion that has no live row (not published yet). */
    private static LiveExcursionRow placeholder(ExcursionRow row) {
        return new LiveExcursionRow(null, row.id(), row.slug(), row.type(), row.transferRequirement(),
                row.confirmationMode(), State.REMOVED, null, null, null, null, 0, 0, 0, 0, null, null, null, null, false);
    }
}
