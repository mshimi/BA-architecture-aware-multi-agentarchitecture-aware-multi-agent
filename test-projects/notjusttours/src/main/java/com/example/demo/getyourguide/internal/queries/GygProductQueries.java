package com.example.demo.getyourguide.internal.queries;

import com.example.demo.getyourguide.internal.domain.product.ProductState;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import java.time.LocalTime;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState;
import com.example.demo.getyourguide.internal.domain.shared.AuditTrail;
import com.example.demo.getyourguide.internal.domain.shared.DateRange;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReadinessReport;

/** Admin list projection. Reads saved local products without loading or changing their aggregates. */
public interface GygProductQueries {
    /** Newest first, stable identity order for ties. Null environment includes all channel environments. */
    Page list(Query query);

    /** Saved owner and child details in one environment. Missing or wrong-environment IDs return empty. */
    Optional<Details> find(ChannelEnvironment environment, UUID productId);

    /** {@code readiness} says whether the product can be enabled now (an enabled, ready option exists) and names the channel policy issues. */
    record Details(UUID id, long version, ChannelEnvironment environment, ProductState state,
                   ProductContent content, Long remoteActivityId, AuditTrail audit, List<OptionDetails> options,
                   ReadinessReport readiness) {
        public Details { options = List.copyOf(options); }
    }

    /** {@code readiness} is configuration and channel policy only; the lifecycle state is shown separately. */
    record OptionDetails(UUID id, String supplierProductId, Translated<String> title, Translated<String> description,
                         OptionState state, long configurationRevision, ExcursionMapping mapping,
                         Long remoteOptionId, RemoteConnectionState remoteConnectionState,
                         ConfigurationSummary configuration, ReadinessReport readiness) {}

    /** Presence and stored policy choices only; this is not a readiness or live availability calculation. */
    record ConfigurationSummary(String scheduleMode, List<LocalTime> startTimes, List<DateRange> dateRanges,
                                String pricingMode, boolean attendanceConfigured, boolean ticketingConfigured,
                                boolean inventoryConfigured, boolean bookingTermsConfigured, PricingDetails pricing, String ticketingSource) {
        public ConfigurationSummary { startTimes = List.copyOf(startTimes); dateRanges = List.copyOf(dateRanges); }
    }

    record PricingDetails(String currency, List<PriceDetails> prices, java.math.BigDecimal percentage,
                          String adjustmentMethod, String roundingMode) {}
    record PriceDetails(String category, String amount,
                        com.example.demo.getyourguide.internal.domain.shared.QuantityRange participantTier) {}

    record Query(ChannelEnvironment environment, int page, int size) {
        public Query {
            if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
            if (size < 1 || size > 100) throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
    }
    record Summary(UUID id, ChannelEnvironment environment, ProductState state, Translated<String> title,
                   int optionCount, Instant createdAt, Long remoteActivityId) {}
    record Page(List<Summary> items, long total, int page, int size) {
        public Page { items = List.copyOf(items); }
    }
}
