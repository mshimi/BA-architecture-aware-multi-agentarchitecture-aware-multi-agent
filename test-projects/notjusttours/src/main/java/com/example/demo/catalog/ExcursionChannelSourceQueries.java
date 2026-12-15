package com.example.demo.catalog;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.math.BigDecimal;
import com.example.demo.shared.domain.money.Currency;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only source facts for preparing a channel draft, including unpublished excursions.
 * Catalog owns this public contract; channel modules adapt it to their own domain.
 * This is not a live sellability or pricing promise.
 */
public interface ExcursionChannelSourceQueries {
    Optional<Source> findById(UUID excursionId);

    record Source(UUID excursionId, Translated<String> title, Translated<String> description,
                  List<UUID> mediaIds, PickupRequirement pickupRequirement, String meetingPointAddress,
                  List<Transfer> transfers, String destinationCity, String destinationCountry) {
        public Source { mediaIds = List.copyOf(mediaIds); transfers = List.copyOf(transfers); }
        public Source(UUID excursionId, Translated<String> title, Translated<String> description, List<UUID> mediaIds,
                      PickupRequirement pickupRequirement, String meetingPointAddress, List<Transfer> transfers) {
            this(excursionId, title, description, mediaIds, pickupRequirement, meetingPointAddress, transfers, null, null);
        }
    }
    /** Destination facts are the excursion city's English name and its country as ISO 3166-1 alpha-3; null when the city is unknown. */
    /** Active schedule start times in the resolved excursion zone; not dated availability. */
    Optional<DepartureTimes> departureTimes(UUID excursionId);
    record DepartureTimes(String zoneId, List<java.time.LocalTime> startTimes) {
        public DepartureTimes { startTimes = List.copyOf(startTimes); }
    }
    /** Source cost currency and costing basis, without choosing a dated price rule or storefront markup. */
    Optional<PricingProfile> pricingProfile(UUID excursionId);
    record PricingProfile(Currency costCurrency, boolean groupCosting, Integer minimumAge, boolean childrenAllowed,
                          Integer minimumParticipants, Integer maximumParticipants, List<ChildPolicy> childPolicies) {}
    record ChildPolicy(String usage, List<ChildBand> bands) {}
    record ChildBand(int ageFrom, int ageTo, int percentage) {}
    enum PickupRequirement { REQUIRED, OPTIONAL, UNAVAILABLE }
    record Transfer(UUID ruleId, UUID areaId, UUID cityId, Currency currency, BigDecimal amount,
                    int earliestMinutes, int latestMinutes) {}
}

