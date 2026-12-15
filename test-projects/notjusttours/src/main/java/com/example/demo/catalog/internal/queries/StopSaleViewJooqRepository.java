package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_STOP_SALES;
import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_STOP_SALE_PERIODS;

import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleStatus;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionStopSalePeriodsRecord;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionStopSalesRecord;
import com.example.demo.catalog.internal.queries.views.StopSaleRow;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * Read repository projecting {@code excursion_stop_sales} rows (with their {@code excursion_stop_sale_periods}
 * children) into {@link StopSaleRow}s on the generated jOOQ meta-model — same design as
 * {@link ScheduleViewJooqRepository} / {@link PriceViewJooqRepository} / {@link OfferViewJooqRepository}, but with
 * a nested collection: the parent page is fetched first, then the periods for that page are batch-loaded and
 * grouped by stop-sale id. Joining instead would fan the parent rows out by their period count and break
 * {@code limit}/{@code offset} pagination.
 */
@Repository
@Transactional(readOnly = true)
class StopSaleViewJooqRepository {

    private final DSLContext dsl;

    private final java.time.Clock clock;

    StopSaleViewJooqRepository(DSLContext dsl, java.time.Clock clock) {
        this.dsl = dsl;
        this.clock = clock;
    }

    /**
     * A page of the excursion's stop-sales as {@link StopSaleRow}s, ordered newest-first. {@code active} means
     * <strong>live</strong> — status {@code ACTIVE} and still relevant (at least one period ending today or later):
     * {@code true} returns <strong>all</strong> live stop-sales (the page {@code size} is ignored), {@code false}
     * the rest (inactive, or every period already past), {@code null} every stop-sale — the last two paged.
     */
    Page<StopSaleRow> searchViews(UUID excursionId, Boolean active, Pageable pageable) {
        Condition where = conditions(excursionId, active);
        var ordered = dsl.selectFrom(EXCURSION_STOP_SALES).where(where).orderBy(orderBy(pageable));
        if (Boolean.TRUE.equals(active)) {
            return new PageImpl<>(assemble(ordered.fetch()));
        }
        List<ExcursionStopSalesRecord> parents = ordered
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch();
        return PageableExecutionUtils.getPage(assemble(parents), pageable,
                () -> dsl.fetchCount(EXCURSION_STOP_SALES, where));
    }

    /**
     * Typed dynamic filter, scoped to the excursion. "Live" = {@code status = ACTIVE AND} it still shuts a future
     * (or today's) departure — a period with {@code period_to >= today}; {@code active=true} keeps only those,
     * {@code active=false} keeps the complement (inactive, or every period already ended), {@code null} applies no
     * lifecycle filter.
     */
    private Condition conditions(UUID excursionId, Boolean active) {
        Condition where = EXCURSION_STOP_SALES.EXCURSION_ID.eq(excursionId);
        if (active == null) {
            return where;
        }
        LocalDate today = BusinessTime.today(clock);
        Condition relevant = DSL.exists(DSL.selectOne()
                .from(EXCURSION_STOP_SALE_PERIODS)
                .where(EXCURSION_STOP_SALE_PERIODS.STOP_SALE_ID.eq(EXCURSION_STOP_SALES.ID)
                        .and(EXCURSION_STOP_SALE_PERIODS.PERIOD_TO.ge(today))));
        if (active) {
            return where.and(EXCURSION_STOP_SALES.STATUS.eq(StopSaleStatus.ACTIVE.name()).and(relevant));
        }
        return where.and(EXCURSION_STOP_SALES.STATUS.ne(StopSaleStatus.ACTIVE.name()).or(DSL.not(relevant)));
    }

    // ── Parent + children assembly ────────────────────────────────────────────────────────────────────────

    /** Turn a page of parent records into rows, batch-loading and nesting their periods. */
    private List<StopSaleRow> assemble(List<ExcursionStopSalesRecord> parents) {
        if (parents.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = parents.stream().map(p -> p.get(EXCURSION_STOP_SALES.ID)).toList();
        Map<UUID, List<StopSaleRow.PeriodRow>> periodsById = fetchPeriods(ids);
        return parents.stream()
                .map(p -> toRow(p, periodsById.getOrDefault(p.get(EXCURSION_STOP_SALES.ID), List.of())))
                .toList();
    }

    /** All periods for the given stop-sale ids, grouped by stop-sale id, each ordered by start then end date. */
    private Map<UUID, List<StopSaleRow.PeriodRow>> fetchPeriods(List<UUID> stopSaleIds) {
        return dsl.selectFrom(EXCURSION_STOP_SALE_PERIODS)
                .where(EXCURSION_STOP_SALE_PERIODS.STOP_SALE_ID.in(stopSaleIds))
                .orderBy(EXCURSION_STOP_SALE_PERIODS.PERIOD_FROM.asc(), EXCURSION_STOP_SALE_PERIODS.PERIOD_TO.asc())
                .fetchGroups(EXCURSION_STOP_SALE_PERIODS.STOP_SALE_ID, this::toPeriod);
    }

    /** The requested sort followed by stable tiebreakers ({@code created_at desc}, unique {@code id}). */
    private List<SortField<?>> orderBy(Pageable pageable) {
        List<SortField<?>> fields = new ArrayList<>();
        pageable.getSort().forEach(order -> {
            Field<?> column = sortColumn(order.getProperty());
            fields.add(order.isAscending() ? column.asc() : column.desc());
        });
        fields.add(EXCURSION_STOP_SALES.CREATED_AT.desc());
        fields.add(EXCURSION_STOP_SALES.ID.asc());
        return fields;
    }

    private static Field<?> sortColumn(String property) {
        return switch (property) {
            case "createdAt" -> EXCURSION_STOP_SALES.CREATED_AT;
            case "status" -> EXCURSION_STOP_SALES.STATUS;
            case "reason" -> EXCURSION_STOP_SALES.REASON;
            default -> throw new IllegalArgumentException("Unsortable stop-sale property: " + property);
        };
    }

    // ── Row mapping (enum column by name; period start-times jsonb via the shared mapper) ──────────────────

    private StopSaleRow toRow(ExcursionStopSalesRecord r, List<StopSaleRow.PeriodRow> periods) {
        return new StopSaleRow(
                r.get(EXCURSION_STOP_SALES.ID),
                r.get(EXCURSION_STOP_SALES.EXCURSION_ID),
                r.get(EXCURSION_STOP_SALES.REASON),
                periods,
                enumOf(r.get(EXCURSION_STOP_SALES.STATUS), StopSaleStatus.class),
                instant(r.get(EXCURSION_STOP_SALES.CREATED_AT)),
                instant(r.get(EXCURSION_STOP_SALES.DEACTIVATED_AT)),
                r.get(EXCURSION_STOP_SALES.CREATED_BY),
                r.get(EXCURSION_STOP_SALES.UPDATED_BY));
    }

    private StopSaleRow.PeriodRow toPeriod(ExcursionStopSalePeriodsRecord r) {
        return new StopSaleRow.PeriodRow(
                r.get(EXCURSION_STOP_SALE_PERIODS.PERIOD_FROM),
                r.get(EXCURSION_STOP_SALE_PERIODS.PERIOD_TO),
                readJson(r.get(EXCURSION_STOP_SALE_PERIODS.START_TIMES), new TypeReference<List<String>>() {}));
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
