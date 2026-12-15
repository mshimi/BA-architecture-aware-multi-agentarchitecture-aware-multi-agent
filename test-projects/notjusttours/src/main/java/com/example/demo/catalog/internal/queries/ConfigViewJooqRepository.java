package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_COMMERCIAL_CONFIGS;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfigStatus;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionCommercialConfigsRecord;
import com.example.demo.catalog.internal.queries.views.ConfigRow;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read repository projecting the single {@code excursion_commercial_configs} row (keyed by excursion id) into a
 * {@link ConfigRow} — same design as the other commercials read repos. There is at most one row per excursion, so
 * this returns an {@link Optional}; the never-null default when there is none is the facade's concern
 * ({@code CommercialsQueries.config}), not this layer's.
 *
 * <p>The nullable {@code reference_pax} / {@code rate_window_days} columns are coerced here to their domain
 * defaults (null / non-positive → the default), mirroring {@code CommercialConfig}'s own accessors so an old or
 * partial row reads back exactly as the domain would read it.
 */
@Repository
@Transactional(readOnly = true)
class ConfigViewJooqRepository {

    private final DSLContext dsl;

    ConfigViewJooqRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** The excursion's persisted config, if it has one. */
    Optional<ConfigRow> find(UUID excursionId) {
        return dsl.selectFrom(EXCURSION_COMMERCIAL_CONFIGS)
                .where(EXCURSION_COMMERCIAL_CONFIGS.EXCURSION_ID.eq(excursionId))
                .fetchOptional(this::toRow);
    }

    private ConfigRow toRow(ExcursionCommercialConfigsRecord r) {
        return new ConfigRow(
                r.get(EXCURSION_COMMERCIAL_CONFIGS.EXCURSION_ID),
                enumOf(r.get(EXCURSION_COMMERCIAL_CONFIGS.CONFLICT_STRATEGY), ConflictStrategy.class),
                enumOf(r.get(EXCURSION_COMMERCIAL_CONFIGS.OFFER_STRATEGY), OfferStrategy.class),
                coercePax(r.get(EXCURSION_COMMERCIAL_CONFIGS.REFERENCE_PAX)),
                coerceWindow(r.get(EXCURSION_COMMERCIAL_CONFIGS.RATE_WINDOW_DAYS)),
                enumOf(r.get(EXCURSION_COMMERCIAL_CONFIGS.STATUS), CommercialConfigStatus.class),
                instant(r.get(EXCURSION_COMMERCIAL_CONFIGS.UPDATED_AT)));
    }

    /** A reference pax must be a positive party size; a null / non-positive stored value reads back as the default. */
    private static int coercePax(Integer referencePax) {
        return referencePax != null && referencePax >= 1 ? referencePax : CommercialConfig.DEFAULT_REFERENCE_PAX;
    }

    /** A rate window must be a positive number of days; a null / non-positive stored value reads back as the default. */
    private static int coerceWindow(Integer rateWindowDays) {
        return rateWindowDays != null && rateWindowDays >= 1 ? rateWindowDays : CommercialConfig.DEFAULT_RATE_WINDOW_DAYS;
    }

    private static <E extends Enum<E>> E enumOf(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
