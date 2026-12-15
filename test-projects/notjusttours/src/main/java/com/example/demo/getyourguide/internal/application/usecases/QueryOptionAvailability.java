package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-11. Reads one saved option only. No source HTTP calls, inventory writes, or synthetic products.
 *
 * <p>The answer degrades per departure, never per request: a date without prepared prices is simply
 * absent (GetYourGuide reads that as not offered), a prepared row that no longer matches the option
 * revision or the GYG settings is skipped and logged, and an option that is not ready answers an
 * empty calendar. Only an unknown product or an invalid range is a failure, because the Supplier API
 * counts every error against the integration and a single unprepared date must not take the whole
 * option offline.
 */
@Service @Primary
public class QueryOptionAvailability implements QueryAvailabilityUseCase {
    private static final Logger log = LoggerFactory.getLogger(QueryOptionAvailability.class);
    private final GygProductRepository products; private final GygInventoryPoolRepository pools; private final GygInventoryDayRepository days;
    private final PreparedOptionDepartureRepository prices; private final GygConfigurationRepository settings;
    private final PreparedPrivateDepartureRepository privatePrices; private final Clock clock;

    public QueryOptionAvailability(GygProductRepository products, GygInventoryPoolRepository pools, GygInventoryDayRepository days,
            PreparedOptionDepartureRepository prices, GygConfigurationRepository settings, PreparedPrivateDepartureRepository privatePrices, Clock clock) {
        this.products = products; this.pools = pools; this.days = days; this.prices = prices; this.settings = settings;
        this.privatePrices = privatePrices; this.clock = clock;
    }

    public static boolean allows(GygOption.State option, LocalDate date, LocalTime time) {
        return option.configuration() != null && option.configuration().schedule() != null
                && (!(option.configuration().schedule() instanceof RestrictSourceDepartures r)
                    || r.startTimes().contains(time) && (r.dateRanges().isEmpty() || r.dateRanges().stream().anyMatch(d ->
                        (d.from() == null || !date.isBefore(d.from())) && (d.until() == null || !date.isAfter(d.until())))));
    }
    private static <T> Result<T, Failure> fail(FailureKind kind, String message) { return Result.failure(new Failure(kind, message, List.of())); }
    private static Result<Response, Failure> empty(Query q, String reason) {
        log.debug("Availability for {} in {} is empty: {}", q.supplierProductId().value(), q.environment(), reason);
        return Result.success(new Response(q.supplierProductId(), List.of()));
    }

    @Transactional(readOnly = true)
    public Result<Response, Failure> execute(Query q) {
        if (q == null || q.environment() == null || q.supplierProductId() == null || q.fromInclusive() == null || q.toInclusive() == null
                || q.toInclusive().isBefore(q.fromInclusive()) || Duration.between(q.fromInclusive(), q.toInclusive()).compareTo(Duration.ofDays(400)) > 0)
            return fail(FailureKind.INVALID_INPUT, "Choose an inclusive interval of at most 400 days");
        var found = products.findBySupplierProductId(q.environment(), q.supplierProductId());
        if (found.isEmpty()) return fail(FailureKind.NOT_FOUND, "Unknown option supplier product ID");
        var product = found.get().snapshot();
        var o = product.options().stream().filter(x -> x.supplierProductId().equals(q.supplierProductId())).findFirst().orElseThrow();
        if (o.mapping().privatePackage() != null) {
            return privateAvailability(q, product, o);
        }
        var c = o.configuration();
        if (!SalesReadiness.configured(o.mapping(), c).ready() || !(c.ticketing() instanceof TicketingPolicy.Individual tickets))
            return empty(q, "option attendance, schedule, ticketing, prices or inventory are not configured");
        var pool = pools.find(q.environment(), c.inventory().poolId());
        var config = settings.find(q.environment());
        if (pool.isEmpty() || config.isEmpty()) return empty(q, "GYG pool or settings are missing");
        var offers = prices.find(q.environment(), q.supplierProductId(), q.fromInclusive().toInstant(), q.toInclusive().toInstant());
        var inventory = days.findByPool(q.environment(), c.inventory().poolId(),
                q.fromInclusive().withOffsetSameInstant(ZoneOffset.UTC).toLocalDate().minusDays(1),
                q.toInclusive().withOffsetSameInstant(ZoneOffset.UTC).toLocalDate().plusDays(1), 403);
        var byDate = new HashMap<LocalDate, GygInventoryDay>();
        inventory.forEach(d -> byDate.put(d.snapshot().id().date(), d));
        var configured = tickets.categories().stream().map(CategoryDefinition::category).collect(Collectors.toSet());
        boolean lifecycle = SalesReadiness.lifecycle(q.environment(), product.state(), o.state());
        List<OccurrenceView> result = new ArrayList<>();
        int stale = 0;
        for (var offer : offers) {
            var categories = offer.prices().stream().map(CategoryRetailPrice::category).toList();
            if (offer.optionRevision() != o.configurationRevision() || offer.configurationVersion() != config.get().version()
                    || new HashSet<>(categories).size() != categories.size() || !new HashSet<>(categories).equals(configured)
                    || offer.prices().stream().map(p -> p.unitPrice().currency()).distinct().count() != 1) {
                stale++;
                continue;
            }
            int vacancies = 0;
            var departure = offer.departure();
            var day = byDate.get(departure.date());
            if (lifecycle && allows(o, departure.date(), departure.startTime()) && offer.validUntil().isAfter(clock.instant())
                    && config.get().acceptsNewBooking(offer.start().atOffset(ZoneOffset.UTC), clock.instant()) && day != null) {
                var source = day.snapshot().source();
                if (source != null && source.unit() == CapacityUnit.PERSON && source.startTimes().contains(departure.startTime()) && source.zone().equals(departure.zone()))
                    vacancies = day.available(day.bucket(departure.startTime()), pool.get().snapshot().limit(), pool.get().snapshot().paused(), clock.instant());
            }
            result.add(new OccurrenceView(departure, Optional.empty(), vacancies > 0, List.of(),
                    Optional.of(Duration.ofHours(config.get().minimumLeadHours())), offer.prices(),
                    Optional.of(CapacityUnit.PERSON), Optional.of(vacancies), Optional.empty()));
        }
        if (stale > 0) log.warn("Skipped {} prepared departure(s) of {} in {} that no longer match the option revision or GYG settings; refresh prepared prices",
                stale, q.supplierProductId().value(), q.environment());
        return Result.success(new Response(q.supplierProductId(), List.copyOf(result)));
    }

    private Result<Response, Failure> privateAvailability(Query q, GygProduct.State product, GygOption.State option) {
        var c = option.configuration();
        if (!SalesReadiness.configured(option.mapping(), c).ready()) return empty(q, "Private package is not configured");
        var pool = pools.find(q.environment(), c.inventory().poolId());
        var config = settings.find(q.environment());
        if (pool.isEmpty() || config.isEmpty()) return empty(q, "Private inventory or GYG settings are missing");
        var inventory = new HashMap<LocalDate, GygInventoryDay>();
        days.findByPool(q.environment(), c.inventory().poolId(), q.fromInclusive().toLocalDate().minusDays(1),
                q.toInclusive().toLocalDate().plusDays(1), 403).forEach(day -> inventory.put(day.snapshot().id().date(), day));
        var result = new ArrayList<OccurrenceView>();
        for (var offer : privatePrices.find(q.environment(), q.supplierProductId(), q.fromInclusive().toInstant(), q.toInclusive().toInstant())) {
            if (offer.optionRevision() != option.configurationRevision() || offer.configurationVersion() != config.get().version()) continue;
            var departure = offer.departure();
            var day = inventory.get(departure.date());
            int vacancies = 0;
            if (SalesReadiness.lifecycle(q.environment(), product.state(), option.state())
                    && allows(option, departure.date(), departure.startTime()) && offer.validUntil().isAfter(clock.instant())
                    && config.get().acceptsNewBooking(offer.start(), clock.instant()) && day != null) {
                var source = day.snapshot().source();
                if (source != null && source.unit() == CapacityUnit.GROUP && source.scope() == SourceSeatSnapshot.Scope.PER_DEPARTURE
                        && (q.environment() == ChannelEnvironment.SANDBOX || source.origin() == SourceSeatSnapshot.Origin.GYG_MANAGED)
                        && source.participantsPerUnit() >= option.mapping().privatePackage().maximumParticipants()
                        && source.zone().equals(departure.zone()) && source.startTimes().contains(departure.startTime()))
                    vacancies = day.available(day.bucket(departure.startTime()), pool.get().snapshot().limit(), pool.get().snapshot().paused(), clock.instant());
            }
            result.add(new OccurrenceView(departure, Optional.empty(), vacancies > 0, List.of(),
                    Optional.of(Duration.ofHours(config.get().minimumLeadHours())),
                    List.of(new CategoryRetailPrice(TicketCategory.GROUP, offer.sellingPrice(), null)),
                    Optional.of(CapacityUnit.GROUP), Optional.of(vacancies), Optional.empty()));
        }
        return Result.success(new Response(q.supplierProductId(), List.copyOf(result)));
    }
}
