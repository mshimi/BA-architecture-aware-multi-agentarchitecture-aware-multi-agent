package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSION_SCHEDULES;

import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionSchedulesRecord;
import com.example.demo.catalog.internal.queries.views.ScheduleRow;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.DayOfWeek;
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
 * Read repository projecting {@code excursion_schedules} rows into {@link ScheduleRow}s on the generated jOOQ
 * meta-model ({@code EXCURSION_SCHEDULES} — see the {@code jooq-codegen} include in {@code pom.xml}) — same design
 * as {@link ExcursionViewJooqRepository} (typed dynamic filter, DB→row mapping in one place, {@link #toRow}).
 * Reads an excursion's schedules, optionally filtered by lifecycle ({@code active}), paged newest-first.
 *
 * <p>Codegen emits the plain schema types (enum columns as {@link String}, {@code jsonb} as {@link JSON}); the
 * DB→domain mapping lives only in {@link #toRow}, so a schema change never ripples into the build config. The
 * booking-window / departure-window filters are added later.
 */
@Repository
@Transactional(readOnly = true)
class ScheduleViewJooqRepository {

    private final DSLContext dsl;

    private final java.time.Clock clock;

    ScheduleViewJooqRepository(DSLContext dsl, java.time.Clock clock) {
        this.dsl = dsl;
        this.clock = clock;
    }

    /**
     * A page of the excursion's schedules as {@link ScheduleRow}s, ordered newest-first.
     *
     * <p>{@code active} means <strong>currently live</strong> — status {@code ACTIVE} <em>and</em> a season that
     * has not already started ({@code season_from} unbounded/null, or {@code >= today}):
     * <ul>
     *   <li>{@code true} — only the live schedules, and <strong>all</strong> of them (the page {@code size} is
     *       ignored);</li>
     *   <li>{@code false} — the rest (inactive, or a season that already started), paged by {@code size};</li>
     *   <li>{@code null} — every schedule, paged by {@code size}.</li>
     * </ul>
     */
    Page<ScheduleRow> searchViews(UUID excursionId, Boolean active, Pageable pageable) {
        Condition where = conditions(excursionId, active);
        var ordered = dsl.selectFrom(EXCURSION_SCHEDULES).where(where).orderBy(orderBy(pageable));
        if (Boolean.TRUE.equals(active)) {
            // active=true → return every live schedule; the page size is ignored.
            List<ScheduleRow> all = ordered.fetch(this::toRow);
            return new PageImpl<>(all);
        }
        List<ScheduleRow> content = ordered
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch(this::toRow);
        return PageableExecutionUtils.getPage(content, pageable, () -> dsl.fetchCount(EXCURSION_SCHEDULES, where));
    }

    /** Channel preparation uses the source excursion's local date, without pagination. */
    List<ScheduleRow> channelSchedules(UUID excursionId, LocalDate today) {
        return dsl.selectFrom(EXCURSION_SCHEDULES)
                .where(EXCURSION_SCHEDULES.EXCURSION_ID.eq(excursionId))
                .and(EXCURSION_SCHEDULES.STATUS.eq(ScheduleStatus.ACTIVE.name()))
                .and(EXCURSION_SCHEDULES.SEASON_UNTIL.isNull().or(EXCURSION_SCHEDULES.SEASON_UNTIL.ge(today)))
                .fetch(this::toRow);
    }

    /**
     * Typed dynamic filter, always scoped to the excursion. "Live" means {@code status = ACTIVE} and the season has
     * not already <strong>ended</strong> — {@code season_until IS NULL} (unbounded, always running) or
     * {@code season_until >= today}: {@code active=true} keeps only the live schedules; {@code active=false} keeps
     * the complement (inactive, or a season that already ended — {@code season_until < today}, which excludes the
     * null case); {@code null} applies no lifecycle filter.
     *
     * <p>This used to test {@code season_from >= today}, i.e. whether the season had not yet <em>started</em> (Q6).
     * Every schedule mid-season — precisely the rows currently powering quotes — was therefore reported inactive.
     * The bound here now matches the write side ({@code ScheduleJpaRepository.findActiveCurrentByExcursion}) and
     * the sibling offer / stop-sale repositories, which always tested their end bound.
     */
    private Condition conditions(UUID excursionId, Boolean active) {
        Condition where = EXCURSION_SCHEDULES.EXCURSION_ID.eq(excursionId);
        if (active == null) {
            return where;
        }
        LocalDate today = BusinessTime.today(clock);
        Condition liveSeason = EXCURSION_SCHEDULES.SEASON_UNTIL.isNull()
                .or(EXCURSION_SCHEDULES.SEASON_UNTIL.ge(today));
        if (active) {
            return where.and(EXCURSION_SCHEDULES.STATUS.eq(ScheduleStatus.ACTIVE.name()).and(liveSeason));
        }
        return where.and(EXCURSION_SCHEDULES.STATUS.ne(ScheduleStatus.ACTIVE.name())
                .or(EXCURSION_SCHEDULES.SEASON_UNTIL.lt(today)));
    }

    /** The requested sort followed by stable tiebreakers ({@code created_at desc}, unique {@code id}). */
    private List<SortField<?>> orderBy(Pageable pageable) {
        List<SortField<?>> fields = new ArrayList<>();
        pageable.getSort().forEach(order -> {
            Field<?> column = sortColumn(order.getProperty());
            fields.add(order.isAscending() ? column.asc() : column.desc());
        });
        fields.add(EXCURSION_SCHEDULES.CREATED_AT.desc());
        fields.add(EXCURSION_SCHEDULES.ID.asc());
        return fields;
    }

    private static Field<?> sortColumn(String property) {
        return switch (property) {
            case "createdAt" -> EXCURSION_SCHEDULES.CREATED_AT;
            case "status" -> EXCURSION_SCHEDULES.STATUS;
            case "seats" -> EXCURSION_SCHEDULES.SEATS;
            default -> throw new IllegalArgumentException("Unsortable schedule property: " + property);
        };
    }

    // ── Row mapping (enum columns parsed by name; jsonb columns deserialized with the shared mapper) ──────

    private ScheduleRow toRow(ExcursionSchedulesRecord r) {
        return new ScheduleRow(
                r.get(EXCURSION_SCHEDULES.ID),
                r.get(EXCURSION_SCHEDULES.EXCURSION_ID),
                enumOf(r.get(EXCURSION_SCHEDULES.PATTERN_KIND), PatternKind.class),
                readJson(r.get(EXCURSION_SCHEDULES.WEEKDAYS), new TypeReference<List<DayOfWeek>>() {}),
                r.get(EXCURSION_SCHEDULES.WEEK_INTERVAL),
                readJson(r.get(EXCURSION_SCHEDULES.EXPLICIT_DATES), new TypeReference<List<LocalDate>>() {}),
                r.get(EXCURSION_SCHEDULES.SEASON_FROM),
                r.get(EXCURSION_SCHEDULES.SEASON_UNTIL),
                readJson(r.get(EXCURSION_SCHEDULES.START_TIMES), new TypeReference<List<String>>() {}),
                enumOf(r.get(EXCURSION_SCHEDULES.CAPACITY_KIND), CapacityKind.class),
                r.get(EXCURSION_SCHEDULES.SEATS),
                r.get(EXCURSION_SCHEDULES.LEAD_HOURS),
                r.get(EXCURSION_SCHEDULES.HORIZON_DAYS),
                enumOf(r.get(EXCURSION_SCHEDULES.STATUS), ScheduleStatus.class),
                instant(r.get(EXCURSION_SCHEDULES.CREATED_AT)),
                instant(r.get(EXCURSION_SCHEDULES.DEACTIVATED_AT)),
                r.get(EXCURSION_SCHEDULES.CREATED_BY),
                r.get(EXCURSION_SCHEDULES.UPDATED_BY));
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