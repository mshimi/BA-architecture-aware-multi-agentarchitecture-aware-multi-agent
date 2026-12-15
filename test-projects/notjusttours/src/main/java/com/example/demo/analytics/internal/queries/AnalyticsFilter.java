package com.example.demo.analytics.internal.queries;

import com.example.demo.analytics.AnalyticsEvent;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Criteria for the excursion-visit read — every field optional (null = "any"), AND-combined. Narrow to one
 * {@code excursionId}; a date range {@code from}/{@code to} (inclusive days, interpreted in UTC against
 * {@code viewed_at}); a {@code visitorType} / {@code device} / {@code country}; and {@code limit} the ranked
 * breakdown (a null limit falls back to a sane default).
 */
public record AnalyticsFilter(
        UUID excursionId,
        LocalDate from,
        LocalDate to,
        AnalyticsEvent.VisitorType visitorType,
        AnalyticsEvent.DeviceType device,
        String country,
        Integer limit) {

    public static Builder builder() {
        return new Builder();
    }

    /** Fluent builder — set only the criteria you want to filter on. */
    public static final class Builder {
        private UUID excursionId;
        private LocalDate from;
        private LocalDate to;
        private AnalyticsEvent.VisitorType visitorType;
        private AnalyticsEvent.DeviceType device;
        private String country;
        private Integer limit;

        public Builder excursionId(UUID excursionId) {
            this.excursionId = excursionId;
            return this;
        }

        public Builder dateRange(LocalDate from, LocalDate to) {
            this.from = from;
            this.to = to;
            return this;
        }

        public Builder visitorType(AnalyticsEvent.VisitorType visitorType) {
            this.visitorType = visitorType;
            return this;
        }

        public Builder device(AnalyticsEvent.DeviceType device) {
            this.device = device;
            return this;
        }

        public Builder country(String country) {
            this.country = country;
            return this;
        }

        public Builder limit(Integer limit) {
            this.limit = limit;
            return this;
        }

        public AnalyticsFilter build() {
            return new AnalyticsFilter(excursionId, from, to, visitorType, device, country, limit);
        }
    }
}
