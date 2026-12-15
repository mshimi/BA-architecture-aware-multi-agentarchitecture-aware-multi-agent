package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.SoldSeats;
import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence adapter for {@link ExcursionCommercialsRepository}. The aggregate is non-persistent, so this
 * <em>assembles</em> it on demand from its parts: the excursion (loaded by id or slug) plus that excursion's
 * standalone commercial entities — price rules, schedules, stop-sales, offers — and its {@link CommercialConfig}.
 * The commercials side only ever reads the excursion.
 *
 * <p>Each part is fetched by its own private method and {@link #assemble} wires them together, so an assembly is
 * one query per part rather than one join — the parts are separately cached and separately invalidated.
 */
@Repository
class ExcursionCommercialsRepositoryAdapter implements ExcursionCommercialsRepository {

    private static final Logger log = LoggerFactory.getLogger(ExcursionCommercialsRepositoryAdapter.class);

    private final ExcursionRepository excursions;
    private final PriceRuleJpaRepository priceRules;
    private final ScheduleJpaRepository schedules;
    private final StopSaleJpaRepository stopSales;
    private final OfferJpaRepository offers;
    private final CommercialConfigJpaRepository configs;
    private final ObjectProvider<SoldSeatsProvider> soldSeats;
    private final GeographyGateway geography;
    private final java.time.Clock clock;

    ExcursionCommercialsRepositoryAdapter(ExcursionRepository excursions, PriceRuleJpaRepository priceRules,
            ScheduleJpaRepository schedules, StopSaleJpaRepository stopSales, OfferJpaRepository offers,
            CommercialConfigJpaRepository configs, ObjectProvider<SoldSeatsProvider> soldSeats,
            GeographyGateway geography, java.time.Clock clock) {
        this.geography = geography;
        this.clock = clock;
        this.excursions = excursions;
        this.priceRules = priceRules;
        this.schedules = schedules;
        this.stopSales = stopSales;
        this.offers = offers;
        this.configs = configs;
        this.soldSeats = soldSeats;
    }

    /**
     * Write the aggregate back by upserting each of its standalone parts — price rules, schedules, stop-sales,
     * offers and the config. Nothing is deleted: retired rules / deactivated schedules, stop-sales and configs are
     * kept, so a plain {@code saveAll} of the current parts is the whole write. The excursion itself is never
     * written (the commercials side only reads it). Transactional so the parts save all-or-nothing.
     */
    @Override
    @Transactional
    public ExcursionCommercials save(ExcursionCommercials commercials) {
        priceRules.saveAll(commercials.priceRules());
        schedules.saveAll(commercials.schedules());
        stopSales.saveAll(commercials.stopSales());
        offers.saveAll(commercials.offers());
        configs.save(commercials.config());
        return commercials;
    }

    @Override
    public Optional<ExcursionCommercials> findById(UUID excursionId) {
        return fetchExcursion(excursionId).map(this::assemble);
    }

    /** The adapter assembles a fresh instance every call, so the edit load is identical to {@link #findById}. */
    @Override
    public Optional<ExcursionCommercials> findByIdForEdit(UUID excursionId) {
        return fetchExcursion(excursionId).map(this::assemble);
    }

    @Override
    public Optional<ExcursionCommercials> findBySlug(String slug) {
        return fetchExcursionBySlug(slug).map(this::assemble);
    }

    /** Gather an excursion's parts into the aggregate; each part comes from its own fetch method below. */
    private ExcursionCommercials assemble(Excursion excursion) {
        UUID id = excursion.id();
        return new ExcursionCommercials(
                excursion,
                fetchPriceRules(id),
                fetchSchedules(id),
                fetchStopSales(id),
                fetchOffers(id),
                fetchConfig(id),
                soldSeatsFor(id),
                resolveZone(excursion));
    }

    /**
     * The zone this excursion's wall-clock times mean: its own override, else its city's, else the business's.
     *
     * <p>Resolved here rather than inside the aggregate because the city lives in the {@code geography} module and
     * the domain must not reach across that seam. The last fallback is logged: an excursion with no resolvable
     * city is still sellable, and silently pricing it on Cairo time is exactly the kind of quiet wrong answer this
     * whole change exists to remove.
     */
    private ZoneId resolveZone(Excursion excursion) {
        if (excursion.zoneOverride() != null) {
            return excursion.effectiveZone(null);
        }
        UUID cityId = excursion.cityId();
        ZoneId cityZone = cityId == null ? null : geography.cityZoneId(cityId)
                .map(ZoneId::of)
                .orElse(null);
        if (cityZone == null) {
            log.warn("excursion {} has no resolvable city zone (cityId={}); falling back to the business zone {}",
                    excursion.id(), cityId, BusinessTime.ZONE_ID);
        }
        return excursion.effectiveZone(cityZone);
    }

    /**
     * The aggregate's live window onto seats already sold — backed by the {@link SoldSeatsProvider} SPI (the
     * {@code excursionseats} ledger) when one is plugged in, {@link SoldSeats#NONE} otherwise. Deliberately a
     * per-call fetch, never a snapshot: the assembled aggregate sits in the commercials cache, and only a live
     * read keeps a cached aggregate from advertising seats a booking claimed hours ago.
     */
    private SoldSeats soldSeatsFor(UUID excursionId) {
        SoldSeatsProvider provider = soldSeats.getIfAvailable();
        if (provider == null) {
            return SoldSeats.NONE;
        }
        return (from, to) -> {
            if (from == null || to == null) {
                return SoldSeats.EMPTY_WINDOW;
            }
            Map<LocalDate, Map<String, Integer>> held = provider.seatsHeld(excursionId, from, to);
            return new SoldSeats.Window() {
                @Override
                public int held(LocalDate date, String timeSlot) {
                    return held.getOrDefault(date, Map.of()).getOrDefault(timeSlot, 0);
                }

                @Override
                public int heldOn(LocalDate date) {
                    // The pooled day-sum: every slot's holds on the date, whatever slot they claimed.
                    return held.getOrDefault(date, Map.of()).values().stream().mapToInt(Integer::intValue).sum();
                }
            };
        };
    }

    // ── Per-element fetch (implemented one at a time) ───────────────────────────────────────────────────

    private Optional<Excursion> fetchExcursion(UUID excursionId) {
        return excursions.findById(excursionId);
    }

    private Optional<Excursion> fetchExcursionBySlug(String slug) {
        return excursions.findBySlug(slug);
    }

    private List<PriceRule> fetchPriceRules(UUID excursionId) {
        return priceRules.findActiveCurrentByExcursion(excursionId, BusinessTime.today(clock));
    }

    private List<Schedule> fetchSchedules(UUID excursionId) {
        return schedules.findActiveCurrentByExcursion(excursionId, BusinessTime.today(clock));
    }

    private List<StopSale> fetchStopSales(UUID excursionId) {
        return stopSales.findActiveCurrentByExcursion(excursionId, BusinessTime.today(clock));
    }

    private List<Offer> fetchOffers(UUID excursionId) {
        return offers.findActiveCurrentByExcursion(excursionId, BusinessTime.today(clock));
    }

    private CommercialConfig fetchConfig(UUID excursionId) {
        return configs.findById(excursionId)
                .filter(CommercialConfig::isActive)
                .orElseGet(() -> CommercialConfig.defaults(excursionId));
    }
}
