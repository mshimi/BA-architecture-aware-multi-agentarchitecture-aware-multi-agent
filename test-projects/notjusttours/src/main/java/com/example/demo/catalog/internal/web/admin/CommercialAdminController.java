package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.queries.CommercialsQueries;
import com.example.demo.catalog.internal.web.views.ConfigViewMapper;
import com.example.demo.catalog.internal.web.views.ExcursionConfigView;
import com.example.demo.catalog.internal.web.views.OfferView;
import com.example.demo.catalog.internal.web.views.OfferViewMapper;
import com.example.demo.catalog.internal.web.views.PriceView;
import com.example.demo.catalog.internal.web.views.PriceViewMapper;
import com.example.demo.catalog.internal.web.views.ScheduleView;
import com.example.demo.catalog.internal.web.views.ScheduleViewMapper;
import com.example.demo.catalog.internal.web.views.StopSaleView;
import com.example.demo.catalog.internal.web.views.StopSaleViewMapper;
import com.example.demo.shared.Page;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.example.demo.shared.web.PageClamp;

/**
 * Admin read API for an excursion's commercials ({@code /api/admin/excursions/{excursionId}/commercials};
 * ROLE_ADMIN) — the read counterpart to the per-entity write controllers (price rules / offers / schedules /
 * stop-sales / config). Same design as {@link ExcursionAdminController}: the catalog-only
 * {@link CommercialsQueries} does the reads and the per-shape mappers build the views. The {@code /config} read is
 * always present — an excursion with no persisted config resolves to the domain default.
 */
@RestController
@RequestMapping("/api/admin/excursions/{excursionId}/commercials")
class CommercialAdminController {

    private final CommercialsQueries queries;
    private final ScheduleViewMapper scheduleMapper;
    private final PriceViewMapper priceMapper;
    private final OfferViewMapper offerMapper;
    private final StopSaleViewMapper stopSaleMapper;
    private final ConfigViewMapper configMapper;

    CommercialAdminController(CommercialsQueries queries, ScheduleViewMapper scheduleMapper,
            PriceViewMapper priceMapper, OfferViewMapper offerMapper, StopSaleViewMapper stopSaleMapper,
            ConfigViewMapper configMapper) {
        this.queries = queries;
        this.scheduleMapper = scheduleMapper;
        this.priceMapper = priceMapper;
        this.offerMapper = offerMapper;
        this.stopSaleMapper = stopSaleMapper;
        this.configMapper = configMapper;
    }

    /**
     * The excursion's schedules as a page of {@link ScheduleView}s. {@code active=true} returns <strong>all</strong>
     * currently-live schedules (status ACTIVE + a season starting today or later), ignoring {@code size};
     * {@code false} (the rest) and omitted (all) are paged by {@code page}/{@code size}.
     */
    @GetMapping("/schedules")
    Page<ScheduleView> schedules(
            @PathVariable UUID excursionId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Boolean live = active != null ? active : true;

        return scheduleMapper.toPage(queries.schedules(excursionId, live, PageRequest.of(PageClamp.page(page), PageClamp.size(size))));
    }

    /**
     * The excursion's price rules as a page of {@link PriceView}s. {@code active=true} returns <strong>all</strong>
     * currently-live rules (status ACTIVE + a departure window starting today or later), ignoring {@code size};
     * {@code false} (the rest) and omitted (all) are paged by {@code page}/{@code size}.
     */
    @GetMapping("/prices")
    Page<PriceView> prices(
            @PathVariable UUID excursionId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Boolean live = active != null ? active : true;

        return priceMapper.toPage(queries.prices(excursionId, live, PageRequest.of(PageClamp.page(page), PageClamp.size(size))));
    }

    /**
     * The excursion's offers as a page of {@link OfferView}s. {@code active=true} returns <strong>all</strong>
     * still-bookable offers (not withdrawn + a booking window that has not closed — state SCHEDULED or ACTIVE),
     * ignoring {@code size}; {@code false} (withdrawn or expired) and omitted (all) are paged by {@code page}/{@code size}.
     */
    @GetMapping("/offers")
    Page<OfferView> offers(
            @PathVariable UUID excursionId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Boolean live = active != null ? active : true;

        return offerMapper.toPage(queries.offers(excursionId, live, PageRequest.of(PageClamp.page(page), PageClamp.size(size))));
    }

    /**
     * The excursion's stop-sales as a page of {@link StopSaleView}s. {@code active=true} returns <strong>all</strong>
     * live stop-sales (status ACTIVE + at least one period ending today or later), ignoring {@code size};
     * {@code false} (inactive or fully past) and omitted (all) are paged by {@code page}/{@code size}.
     */
    @GetMapping("/stop-sales")
    Page<StopSaleView> stopSales(
            @PathVariable UUID excursionId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Boolean live = active != null ? active : true;

        return stopSaleMapper.toPage(queries.stopSales(excursionId, live, PageRequest.of(PageClamp.page(page), PageClamp.size(size))));
    }

    /**
     * The excursion's commercial config as an {@link ExcursionConfigView} — always present: an excursion with no
     * persisted config resolves to the domain default (cheapest-first / apply-best, reference pax 2, 30-day window).
     */
    @GetMapping("/config")
    ExcursionConfigView config(@PathVariable UUID excursionId) {
        return configMapper.toView(queries.config(excursionId));
    }
}