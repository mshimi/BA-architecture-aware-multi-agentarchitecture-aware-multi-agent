package com.example.demo.getyourguide.internal.domain.configuration;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Environment-wide defaults. No guessed commission; absence is represented by the repository. */
public record GygConfiguration(ChannelEnvironment environment, long version, BigDecimal commissionPercentage,
                               int minimumLeadHours, UUID updatedBy, Instant updatedAt) {
    public GygConfiguration {
        Objects.requireNonNull(environment); Objects.requireNonNull(updatedBy); Objects.requireNonNull(updatedAt);
        if(version < 0) throw new IllegalArgumentException("Invalid configuration version");
        validateCommission(commissionPercentage);
        if(minimumLeadHours < 0 || minimumLeadHours > 8760) throw new IllegalArgumentException("Minimum lead time must be 0 to 8760 whole hours");
    }
    public static void validateCommission(BigDecimal rate) {
        if(rate == null || rate.signum() < 0 || rate.compareTo(new BigDecimal("100")) >= 0 || rate.stripTrailingZeros().scale() > 4)
            throw new IllegalArgumentException("Commission must be 0 to less than 100%, with up to four decimal places");
    }
    /** Departure must be resolved with its actual timezone/offset before applying this elapsed-time cutoff. */
    public Instant bookingDeadline(OffsetDateTime departure) { return departure.toInstant().minus(Duration.ofHours(minimumLeadHours)); }
    public boolean acceptsNewBooking(OffsetDateTime departure, Instant now) { return now.isBefore(bookingDeadline(departure)); }
}
