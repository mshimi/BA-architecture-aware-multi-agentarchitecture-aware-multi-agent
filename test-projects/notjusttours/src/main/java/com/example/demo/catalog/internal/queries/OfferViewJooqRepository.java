package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_OFFERS;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionOffersRecord;
import com.example.demo.catalog.internal.queries.views.OfferRow;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.SortField;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * Read repository projecting {@code excursion_offers} rows into {@link OfferRow}s on the generated jOOQ meta-model
 * ({@code EXCURSION_OFFERS}) — same design as {@link ScheduleViewJooqRepository} / {@link PriceViewJooqRepository}.
 * Reads an excursion's offers, optionally filtered by lifecycle ({@code active}), paged newest-first.
 *
 * <p>Codegen emits enum columns as {@link String} and {@code jsonb} as {@link JSON}; the DB→row mapping (incl. the
 * per-kind {@link Money} amount) lives only in {@link #toRow}. The display {@code OfferState} is derived later in
 * the web mapper — this layer only carries the persisted {@code disabled} flag and the booking window it derives
 * from.
 */
@Repository
@Transactional(readOnly = true)
class OfferViewJooqRepository {

    private final DSLContext dsl;

    private final java.time.Clock clock;

    OfferViewJooqRepository(DSLContext dsl, java.time.Clock clock) {
        this.dsl = dsl;
        this.clock = clock;
    }

    /**
     * A page of the excursion's offers as {@link OfferRow}s, ordered newest-first. {@code active} means
     * <strong>still bookable</strong> — not withdrawn and a booking window that has not closed
     * ({@code disabled = false AND booking_till >= today}, i.e. state SCHEDULED or ACTIVE): {@code true} returns
     * <strong>all</strong> such offers (the page {@code size} is ignored), {@code false} the rest
     * (withdrawn or expired), {@code null} every offer — the last two paged.
     */
    Page<OfferRow> searchViews(UUID excursionId, Boolean active, Pageable pageable) {
        Condition where = conditions(excursionId, active);
        var ordered = dsl.selectFrom(EXCURSION_OFFERS).where(where).orderBy(orderBy(pageable));
        if (Boolean.TRUE.equals(active)) {
            return new PageImpl<>(ordered.fetch(this::toRow));
        }
        List<OfferRow> content = ordered
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch(this::toRow);
        return PageableExecutionUtils.getPage(content, pageable, () -> dsl.fetchCount(EXCURSION_OFFERS, where));
    }

    /**
     * Typed dynamic filter, scoped to the excursion. "Still bookable" = {@code disabled = false AND
     * booking_till >= today}; {@code active=true} keeps only those, {@code active=false} keeps the complement
     * (withdrawn, or a booking window that already closed), {@code null} applies no lifecycle filter.
     */
    private Condition conditions(UUID excursionId, Boolean active) {
        Condition where = EXCURSION_OFFERS.EXCURSION_ID.eq(excursionId);
        if (active == null) {
            return where;
        }
        LocalDate today = BusinessTime.today(clock);
        if (active) {
            return where.and(EXCURSION_OFFERS.DISABLED.isFalse().and(EXCURSION_OFFERS.BOOKING_TILL.ge(today)));
        }
        return where.and(EXCURSION_OFFERS.DISABLED.isTrue().or(EXCURSION_OFFERS.BOOKING_TILL.lt(today)));
    }

    /** The requested sort followed by stable tiebreakers ({@code created_at desc}, unique {@code id}). */
    private List<SortField<?>> orderBy(Pageable pageable) {
        List<SortField<?>> fields = new ArrayList<>();
        pageable.getSort().forEach(order -> {
            Field<?> column = sortColumn(order.getProperty());
            fields.add(order.isAscending() ? column.asc() : column.desc());
        });
        fields.add(EXCURSION_OFFERS.CREATED_AT.desc());
        fields.add(EXCURSION_OFFERS.ID.asc());
        return fields;
    }

    private static Field<?> sortColumn(String property) {
        return switch (property) {
            case "createdAt" -> EXCURSION_OFFERS.CREATED_AT;
            case "priority" -> EXCURSION_OFFERS.PRIORITY;
            case "kind" -> EXCURSION_OFFERS.KIND;
            case "departureFrom" -> EXCURSION_OFFERS.DEPARTURE_FROM;
            case "bookingFrom" -> EXCURSION_OFFERS.BOOKING_FROM;
            default -> throw new IllegalArgumentException("Unsortable offer property: " + property);
        };
    }

    // ── Row mapping (enum column by name; per-kind Money amount via the AttributeOverride columns) ─────────

    private OfferRow toRow(ExcursionOffersRecord r) {
        return new OfferRow(
                r.get(EXCURSION_OFFERS.ID),
                r.get(EXCURSION_OFFERS.EXCURSION_ID),
                enumOf(r.get(EXCURSION_OFFERS.KIND), OfferKind.class),
                r.get(EXCURSION_OFFERS.PERCENT),
                money(r.get(EXCURSION_OFFERS.AMOUNT), r.get(EXCURSION_OFFERS.AMOUNT_CURRENCY)),
                r.get(EXCURSION_OFFERS.DAYS_BEFORE),
                r.get(EXCURSION_OFFERS.DEPARTURE_FROM),
                r.get(EXCURSION_OFFERS.DEPARTURE_TILL),
                r.get(EXCURSION_OFFERS.BOOKING_FROM),
                r.get(EXCURSION_OFFERS.BOOKING_TILL),
                readJson(r.get(EXCURSION_OFFERS.START_TIMES), new TypeReference<List<String>>() {}),
                r.get(EXCURSION_OFFERS.PRIORITY),
                r.get(EXCURSION_OFFERS.DISABLED),
                instant(r.get(EXCURSION_OFFERS.CREATED_AT)),
                r.get(EXCURSION_OFFERS.CREATED_BY),
                r.get(EXCURSION_OFFERS.UPDATED_BY));
    }

    private static Money money(BigDecimal amount, String currency) {
        return amount == null || currency == null ? null : Money.of(amount, Currency.valueOf(currency));
    }

    private static <E extends Enum<E>> E enumOf(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    private <T> T readJson(JSON value, TypeReference<T> type) {
        return value == null ? null : SharedJsonMapper.INSTANCE.readValue(value.data(), type);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}