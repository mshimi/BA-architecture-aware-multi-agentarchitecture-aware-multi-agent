package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_PRICE_RULES;

import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionPriceRulesRecord;
import com.example.demo.catalog.internal.queries.views.PriceRow;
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
 * Read repository projecting {@code excursion_price_rules} rows into {@link PriceRow}s on the generated jOOQ
 * meta-model ({@code EXCURSION_PRICE_RULES}) — same design as {@link ScheduleViewJooqRepository} /
 * {@link ExcursionViewJooqRepository}. Reads an excursion's price rules, optionally filtered by lifecycle
 * ({@code active}), paged newest-first.
 *
 * <p>Codegen emits enum columns as {@link String} and {@code jsonb} as {@link JSON}; the DB→row mapping (incl. the
 * per-person {@link Money} and the group {@link GroupBracket}s) lives only in {@link #toRow}.
 */
@Repository
@Transactional(readOnly = true)
class PriceViewJooqRepository {

    private final DSLContext dsl;

    private final java.time.Clock clock;

    PriceViewJooqRepository(DSLContext dsl, java.time.Clock clock) {
        this.dsl = dsl;
        this.clock = clock;
    }

    /**
     * A page of the excursion's price rules as {@link PriceRow}s, ordered newest-first. {@code active} means
     * <strong>live</strong> — status {@code ACTIVE} and a departure window starting today or later
     * ({@code departure_from >= today}): {@code true} returns <strong>all</strong> live rules (the page
     * {@code size} is ignored), {@code false} the rest, {@code null} every rule — the last two paged.
     */
    Page<PriceRow> searchViews(UUID excursionId, Boolean active, Pageable pageable) {
        Condition where = conditions(excursionId, active);
        var ordered = dsl.selectFrom(EXCURSION_PRICE_RULES).where(where).orderBy(orderBy(pageable));
        if (Boolean.TRUE.equals(active)) {
            return new PageImpl<>(ordered.fetch(this::toRow));
        }
        List<PriceRow> content = ordered
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch(this::toRow);
        return PageableExecutionUtils.getPage(content, pageable, () -> dsl.fetchCount(EXCURSION_PRICE_RULES, where));
    }

    /**
     * Typed dynamic filter, scoped to the excursion. "Live" = {@code status = ACTIVE} and the departure window has
     * not already <strong>ended</strong> ({@code departure_till IS NULL}, i.e. open-ended, or
     * {@code departure_till >= today}); {@code active=true} keeps only the live rules, {@code active=false} keeps
     * the complement (inactive, or a departure window that already closed), {@code null} applies no lifecycle
     * filter.
     *
     * <p>This used to test {@code departure_from >= today}, i.e. whether the window had not yet <em>opened</em>
     * (Q6). A rule whose window opened last month and runs for months — the rule actually pricing bookings today —
     * was therefore reported inactive. The bound now matches the write side
     * ({@code PriceRuleJpaRepository}, which tests {@code departure.till}) and the sibling repositories.
     */
    private Condition conditions(UUID excursionId, Boolean active) {
        Condition where = EXCURSION_PRICE_RULES.EXCURSION_ID.eq(excursionId);
        if (active == null) {
            return where;
        }
        LocalDate today = BusinessTime.today(clock);
        Condition liveWindow = EXCURSION_PRICE_RULES.DEPARTURE_TILL.isNull()
                .or(EXCURSION_PRICE_RULES.DEPARTURE_TILL.ge(today));
        if (active) {
            return where.and(EXCURSION_PRICE_RULES.STATUS.eq(PriceRuleStatus.ACTIVE.name()).and(liveWindow));
        }
        return where.and(EXCURSION_PRICE_RULES.STATUS.ne(PriceRuleStatus.ACTIVE.name())
                .or(EXCURSION_PRICE_RULES.DEPARTURE_TILL.lt(today)));
    }

    /** The requested sort followed by stable tiebreakers ({@code created_at desc}, unique {@code id}). */
    private List<SortField<?>> orderBy(Pageable pageable) {
        List<SortField<?>> fields = new ArrayList<>();
        pageable.getSort().forEach(order -> {
            Field<?> column = sortColumn(order.getProperty());
            fields.add(order.isAscending() ? column.asc() : column.desc());
        });
        fields.add(EXCURSION_PRICE_RULES.CREATED_AT.desc());
        fields.add(EXCURSION_PRICE_RULES.ID.asc());
        return fields;
    }

    private static Field<?> sortColumn(String property) {
        return switch (property) {
            case "createdAt" -> EXCURSION_PRICE_RULES.CREATED_AT;
            case "priority" -> EXCURSION_PRICE_RULES.PRIORITY;
            case "status" -> EXCURSION_PRICE_RULES.STATUS;
            case "departureFrom" -> EXCURSION_PRICE_RULES.DEPARTURE_FROM;
            default -> throw new IllegalArgumentException("Unsortable price-rule property: " + property);
        };
    }

    // ── Row mapping (enum columns by name; per-person Money + brackets jsonb via the shared mapper) ────────

    private PriceRow toRow(ExcursionPriceRulesRecord r) {
        return new PriceRow(
                r.get(EXCURSION_PRICE_RULES.ID),
                r.get(EXCURSION_PRICE_RULES.EXCURSION_ID),
                r.get(EXCURSION_PRICE_RULES.DEPARTURE_FROM),
                r.get(EXCURSION_PRICE_RULES.DEPARTURE_TILL),
                r.get(EXCURSION_PRICE_RULES.BOOKING_FROM),
                r.get(EXCURSION_PRICE_RULES.BOOKING_TILL),
                readJson(r.get(EXCURSION_PRICE_RULES.START_TIMES), new TypeReference<List<String>>() {}),
                r.get(EXCURSION_PRICE_RULES.PRIORITY),
                enumOf(r.get(EXCURSION_PRICE_RULES.STATUS), PriceRuleStatus.class),
                money(r.get(EXCURSION_PRICE_RULES.PRICE_PER_PERSON_AMOUNT),
                        r.get(EXCURSION_PRICE_RULES.PRICE_PER_PERSON_CURRENCY)),
                readJson(r.get(EXCURSION_PRICE_RULES.BRACKETS), new TypeReference<List<GroupBracket>>() {}),
                instant(r.get(EXCURSION_PRICE_RULES.CREATED_AT)),
                instant(r.get(EXCURSION_PRICE_RULES.DEACTIVATED_AT)),
                r.get(EXCURSION_PRICE_RULES.CREATED_BY),
                r.get(EXCURSION_PRICE_RULES.UPDATED_BY));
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