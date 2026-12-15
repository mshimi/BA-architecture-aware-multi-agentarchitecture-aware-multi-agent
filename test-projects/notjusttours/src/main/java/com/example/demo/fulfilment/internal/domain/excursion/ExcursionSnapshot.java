package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The excursion as the customer saw it when they booked — frozen at confirmation. The catalog may rename,
 * re-edit or unpublish afterwards; this copy never changes. City and country are frozen as resolved names —
 * a name stays renderable when an id dies.
 *
 * <p>A record because it is stored as JSONB. The {@code amendmentRule} here is the record of what was shown;
 * the governing copy lives in {@code BookingFields}.
 */
public record ExcursionSnapshot(
        Translated<String> title,
        Kind kind,
        Translated<String> shortDescription,
        List<ItineraryStep> itinerary,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        UUID coverImageId,
        Integer durationMinutes,
        UUID cityId,
        Translated<String> cityName,
        Translated<String> countryName,
        BookingFields.AmendmentRule amendmentRule,

        /**
         * Whether the hotel pickup could be gone without, as the excursion stood when this was sold.
         *
         * <p>Frozen here with everything else, and read long afterwards: it is what decides whether the pickup
         * may be cancelled on its own. An operator who later marks the excursion {@code OPTIONAL} has not
         * given every past customer the right to drop a pickup they were required to take, and one who marks
         * it {@code REQUIRED} has not taken away a choice somebody already made.
         */
        PickupRequirement pickupRequirement,

        Instant frozenAt) {

    public ExcursionSnapshot {
        itinerary = itinerary == null ? List.of() : List.copyOf(itinerary);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** How an excursion is priced and run. */
    /**
     * Whether this excursion's hotel pickup could be gone without.
     *
     * <p>Fulfilment's own copy, mapped at mint time from the mirror {@code ExcursionSnapshotQueries} publishes.
     * A frozen fact should not change shape because the module it came from refactored.
     */
    public enum PickupRequirement {

        /** Part of the excursion. The pickup cannot be cancelled on its own. */
        REQUIRED,

        /** Offered, and droppable — the customer can choose to make their own way instead. */
        OPTIONAL,

        /** Never offered. There is nothing to drop. */
        UNAVAILABLE
    }

    public enum Kind {

        /** Sold seat by seat, alongside other parties. */
        SHARED,

        /** Sold whole, to one party. */
        PRIVATE
    }

    /** One step of the published itinerary. */
    public record ItineraryStep(Translated<String> title, Translated<String> description) {
    }

    /** Collects the components, then builds the record in one go. */
    public static class Builder {

        private Translated<String> title;
        private Kind kind;
        private Translated<String> shortDescription;
        private List<ItineraryStep> itinerary;
        private Translated<String> meetingPointDescription;
        private String meetingPointAddress;
        private UUID coverImageId;
        private Integer durationMinutes;
        private UUID cityId;
        private Translated<String> cityName;
        private Translated<String> countryName;
        private BookingFields.AmendmentRule amendmentRule;
        private PickupRequirement pickupRequirement;
        private Instant frozenAt;

        private Builder() {
        }

        public Builder title(Translated<String> title) {
            this.title = title;
            return this;
        }

        public Builder kind(Kind kind) {
            this.kind = kind;
            return this;
        }

        public Builder shortDescription(Translated<String> shortDescription) {
            this.shortDescription = shortDescription;
            return this;
        }

        public Builder itinerary(List<ItineraryStep> itinerary) {
            this.itinerary = itinerary;
            return this;
        }

        public Builder meetingPointDescription(Translated<String> meetingPointDescription) {
            this.meetingPointDescription = meetingPointDescription;
            return this;
        }

        public Builder meetingPointAddress(String meetingPointAddress) {
            this.meetingPointAddress = meetingPointAddress;
            return this;
        }

        public Builder coverImageId(UUID coverImageId) {
            this.coverImageId = coverImageId;
            return this;
        }

        public Builder durationMinutes(Integer durationMinutes) {
            this.durationMinutes = durationMinutes;
            return this;
        }

        public Builder cityId(UUID cityId) {
            this.cityId = cityId;
            return this;
        }

        public Builder cityName(Translated<String> cityName) {
            this.cityName = cityName;
            return this;
        }

        public Builder countryName(Translated<String> countryName) {
            this.countryName = countryName;
            return this;
        }

        public Builder pickupRequirement(PickupRequirement pickupRequirement) {
            this.pickupRequirement = pickupRequirement;
            return this;
        }

        public Builder amendmentRule(BookingFields.AmendmentRule amendmentRule) {
            this.amendmentRule = amendmentRule;
            return this;
        }

        public Builder frozenAt(Instant frozenAt) {
            this.frozenAt = frozenAt;
            return this;
        }

        public ExcursionSnapshot build() {
            return new ExcursionSnapshot(title, kind, shortDescription, itinerary, meetingPointDescription,
                    meetingPointAddress, coverImageId, durationMinutes, cityId, cityName, countryName,
                    amendmentRule, pickupRequirement, frozenAt);
        }
    }
}
