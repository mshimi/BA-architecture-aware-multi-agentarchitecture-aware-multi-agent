package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.queries.views.ConfigRow;
import com.example.demo.catalog.internal.queries.views.OfferRow;
import com.example.demo.catalog.internal.queries.views.PriceRow;
import com.example.demo.catalog.internal.queries.views.ScheduleRow;
import com.example.demo.catalog.internal.queries.views.StopSaleRow;
import com.example.demo.shared.annotations.Queries;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Read side for an excursion's commercials (pricing, schedules, offers, stop-sales, config). Returns the
 * queries-layer row views built from the aggregate rows (see the {@code *ViewJooqRepository}s). The config read is
 * never empty — an excursion with no persisted config resolves to the domain default.
 */
@Queries
public class CommercialsQueries {

    private final ScheduleViewJooqRepository scheduleRepository;
    private final PriceViewJooqRepository priceRepository;
    private final OfferViewJooqRepository offerRepository;
    private final StopSaleViewJooqRepository stopSaleRepository;
    private final ConfigViewJooqRepository configRepository;

    CommercialsQueries(ScheduleViewJooqRepository scheduleRepository, PriceViewJooqRepository priceRepository,
            OfferViewJooqRepository offerRepository, StopSaleViewJooqRepository stopSaleRepository,
            ConfigViewJooqRepository configRepository) {
        this.scheduleRepository = scheduleRepository;
        this.priceRepository = priceRepository;
        this.offerRepository = offerRepository;
        this.stopSaleRepository = stopSaleRepository;
        this.configRepository = configRepository;
    }

    /**
     * A page of the excursion's schedules as {@link ScheduleRow}s. {@code active=true} selects the currently-live
     * ones (status ACTIVE + a season that has not ended) and returns <strong>all</strong> of them (the page
     * {@code size} is ignored); {@code false} returns the rest and {@code null} returns every schedule — both
     * paged (see {@link ScheduleViewJooqRepository#searchViews}).
     */
    public Page<ScheduleRow> schedules(UUID excursionId, Boolean active, Pageable pageable) {
        return scheduleRepository.searchViews(excursionId, active, pageable);
    }

    /**
     * A page of the excursion's price rules as {@link PriceRow}s. {@code active=true} selects the currently-live
     * ones (status ACTIVE + a departure window that has not closed) and returns <strong>all</strong> of them
     * (the page {@code size} is ignored); {@code false} returns the rest and {@code null} returns every rule — both
     * paged (see {@link PriceViewJooqRepository#searchViews}).
     */
    public Page<PriceRow> prices(UUID excursionId, Boolean active, Pageable pageable) {
        return priceRepository.searchViews(excursionId, active, pageable);
    }

    /**
     * A page of the excursion's offers as {@link OfferRow}s. {@code active=true} selects the still-bookable ones
     * (not withdrawn + a booking window that has not closed) and returns <strong>all</strong> of them (the page
     * {@code size} is ignored); {@code false} returns the rest (withdrawn or expired) and {@code null} returns
     * every offer — both paged (see {@link OfferViewJooqRepository#searchViews}).
     */
    public Page<OfferRow> offers(UUID excursionId, Boolean active, Pageable pageable) {
        return offerRepository.searchViews(excursionId, active, pageable);
    }

    /**
     * A page of the excursion's stop-sales as {@link StopSaleRow}s. {@code active=true} selects the live ones
     * (status ACTIVE + at least one period ending today or later) and returns <strong>all</strong> of them (the
     * page {@code size} is ignored); {@code false} returns the rest (inactive, or every period already past) and
     * {@code null} returns every stop-sale — both paged (see {@link StopSaleViewJooqRepository#searchViews}).
     */
    public Page<StopSaleRow> stopSales(UUID excursionId, Boolean active, Pageable pageable) {
        return stopSaleRepository.searchViews(excursionId, active, pageable);
    }

    /**
     * The excursion's commercial config as a {@link ConfigRow} — <strong>never null</strong>: when the excursion
     * has no persisted config, the domain default ({@link ConfigRow#defaults}) applies.
     */
    public ConfigRow config(UUID excursionId) {
        return configRepository.find(excursionId).orElseGet(() -> ConfigRow.defaults(excursionId));
    }
}