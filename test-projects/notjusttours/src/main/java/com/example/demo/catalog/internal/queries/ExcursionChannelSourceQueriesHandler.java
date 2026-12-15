package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.ExcursionChannelSourceQueries;
import java.util.LinkedHashSet;
import com.example.demo.catalog.internal.external.GeographyGateway;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Maps the existing catalog read model without changing source aggregates or importing a channel. */
@Component
class ExcursionChannelSourceQueriesHandler implements ExcursionChannelSourceQueries {
    private final ExcursionQueries queries;
    private final GeographyGateway geography;
    private final ScheduleViewJooqRepository schedules;
    private final java.time.Clock clock;
    ExcursionChannelSourceQueriesHandler(ExcursionQueries queries, GeographyGateway geography, ScheduleViewJooqRepository schedules, java.time.Clock clock) {
        this.queries = queries; this.geography = geography; this.schedules = schedules; this.clock = clock;
    }

    public Optional<DepartureTimes> departureTimes(UUID id) {
        return queries.byId(id).map(row -> {
            var zone = java.time.ZoneId.of(row.zoneId() != null ? row.zoneId()
                    : (row.cityId() == null ? Optional.<String>empty() : geography.cityZoneId(row.cityId()))
                        .orElse(com.example.demo.shared.domain.time.BusinessTime.ZONE_ID));
            var today = java.time.LocalDate.now(clock.withZone(zone));
            var times = schedules.channelSchedules(id, today).stream()
                    .filter(schedule -> schedule.patternKind() != com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind.EXPLICIT_DATES
                            || schedule.explicitDates().stream().anyMatch(date -> !date.isBefore(today)
                                && (schedule.seasonFrom() == null || !date.isBefore(schedule.seasonFrom()))
                                && (schedule.seasonUntil() == null || !date.isAfter(schedule.seasonUntil()))))
                    .flatMap(schedule -> schedule.startTimes().stream()).map(java.time.LocalTime::parse).distinct().sorted().toList();
            return new DepartureTimes(zone.getId(), times);
        });
    }

    /** Geography stores ISO 3166-1 alpha-2; the channel contract wants alpha-3. Unknown codes stay null. */
    static String alpha3(String iso) {
        if (iso == null) return null;
        var code = iso.strip().toUpperCase();
        if (code.length() == 3) return code;
        try { return code.length() == 2 ? java.util.Locale.of("", code).getISO3Country() : null; }
        catch (java.util.MissingResourceException unknown) { return null; }
    }
    public Optional<PricingProfile> pricingProfile(UUID id) {
        return queries.byId(id).map(row -> new PricingProfile(row.costCurrency(), row.type().usesGroupBrackets(),row.minAge(),row.childrenAllowed(),row.minPax(),row.maxPax(),
            row.childrenPolicies().stream().map(p -> new ChildPolicy(p.usage().name(),p.bands().stream()
                .map(a -> new ChildBand(a.ageFrom(),a.ageTo(),a.percentage())).toList())).toList()));
    }

    public Optional<Source> findById(UUID id) {
        return queries.byId(id).map(row -> {
            var media = new LinkedHashSet<UUID>();
            if (row.coverImageId() != null) media.add(row.coverImageId());
            media.addAll(row.imageIds());
            media.addAll(row.videoIds());
            var city = row.cityId() == null ? Optional.<GeographyGateway.CityDetailInfo>empty() : geography.city(row.cityId());
            return new Source(row.id(), row.title(), row.longDescription(), media.stream().toList(),
                    PickupRequirement.valueOf(row.transferRequirement().name()), row.meetingPointAddress(),
                    row.areaTransfers().stream().map(area -> new Transfer(area.id(), area.areaId(),
                            geography.areaSummary(area.areaId()).map(GeographyGateway.AreaInfo::cityId).orElse(null),
                            row.costCurrency(), area.amount(), area.earliestMinutes(), area.latestMinutes())).toList(),
                    city.map(c -> c.name().getExact(com.example.demo.language.Language.ENGLISH).orElse(null)).orElse(null),
                    city.map(GeographyGateway.CityDetailInfo::countryIsoCode).map(ExcursionChannelSourceQueriesHandler::alpha3).orElse(null));
        });
    }
}
