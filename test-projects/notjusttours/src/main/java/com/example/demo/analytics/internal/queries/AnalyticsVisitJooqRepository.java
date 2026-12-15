package com.example.demo.analytics.internal.queries;

import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

import com.example.demo.analytics.internal.queries.views.ExcursionVisitCount;
import com.example.demo.analytics.internal.queries.views.ExcursionVisitSeries;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read repository over the {@code excursion_visits} log — folds the raw visit rows into counts. Plain-SQL jOOQ
 * ({@code field}/{@code table}, no generated meta-model), self-contained in the analytics module, all filter → SQL
 * mapping in {@link #conditions}. Dates filter {@code viewed_at} as a half-open UTC range.
 */
@Repository
@Transactional(readOnly = true)
class AnalyticsVisitJooqRepository {

    private static final Table<Record> VISITS = table("excursion_visits");
    private static final int DEFAULT_LIMIT = 50;

    private final DSLContext dsl;

    AnalyticsVisitJooqRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Views per excursion, most-viewed first, bounded by the filter's limit. */
    List<ExcursionVisitCount> countsByExcursion(AnalyticsFilter filter) {
        int limit = filter.limit() != null && filter.limit() > 0 ? filter.limit() : DEFAULT_LIMIT;
        Field<Integer> visits = count();
        return dsl.select(field("excursion_id", UUID.class), visits.as("visits"))
                .from(VISITS)
                .where(conditions(filter))
                .groupBy(field("excursion_id"))
                .orderBy(visits.desc())
                .limit(limit)
                .fetch(record -> new ExcursionVisitCount(
                        record.get("excursion_id", UUID.class), record.get("visits", Long.class)));
    }

    /** Total matching views (across all excursions). */
    long totalVisits(AnalyticsFilter filter) {
        Long total = dsl.select(count()).from(VISITS).where(conditions(filter)).fetchOne(0, Long.class);
        return total == null ? 0L : total;
    }

    /** Matching views bucketed over time ({@code bucket} is a {@code date_trunc} unit), oldest first. */
    List<ExcursionVisitSeries.Bucket> visitSeries(AnalyticsFilter filter, String bucket) {
        Field<LocalDate> bucketStart = org.jooq.impl.DSL.field(
                "cast(date_trunc({0}, viewed_at) as date)", LocalDate.class, org.jooq.impl.DSL.inline(bucket));
        Field<Integer> visits = count();
        return dsl.select(bucketStart.as("bucket"), visits.as("visits"))
                .from(VISITS)
                .where(conditions(filter))
                .groupBy(field("1", Integer.class))
                .orderBy(field("1", Integer.class))
                .fetch(record -> new ExcursionVisitSeries.Bucket(
                        record.get("bucket", LocalDate.class), record.get("visits", Long.class)));
    }

    private static Condition conditions(AnalyticsFilter f) {
        Condition c = noCondition();
        if (f.excursionId() != null) {
            c = c.and(field("excursion_id", UUID.class).eq(f.excursionId()));
        }
        if (f.from() != null) {
            c = c.and(field("viewed_at", OffsetDateTime.class).ge(atUtc(f.from())));
        }
        if (f.to() != null) {
            c = c.and(field("viewed_at", OffsetDateTime.class).lt(atUtc(f.to().plusDays(1))));
        }
        if (f.visitorType() != null) {
            c = c.and(field("visitor_type", String.class).eq(f.visitorType().name()));
        }
        if (f.device() != null) {
            c = c.and(field("device", String.class).eq(f.device().name()));
        }
        if (f.country() != null) {
            c = c.and(field("country", String.class).eq(f.country()));
        }
        return c;
    }

    private static OffsetDateTime atUtc(LocalDate date) {
        return OffsetDateTime.of(date, LocalTime.MIDNIGHT, ZoneOffset.UTC);
    }
}
