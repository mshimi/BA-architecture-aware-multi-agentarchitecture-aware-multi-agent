package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSIONS;
import static org.jooq.impl.DSL.noCondition;

import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.content.Highlights;
import com.example.demo.catalog.internal.domain.excursion.content.Itinerary;
import com.example.demo.catalog.internal.domain.excursion.content.LongDescription;
import com.example.demo.catalog.internal.domain.excursion.content.MeetingPoint;
import com.example.demo.catalog.internal.domain.excursion.content.ShortDescription;
import com.example.demo.catalog.internal.domain.excursion.content.Title;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.jooq.tables.records.ExcursionsRecord;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.ExcursionStats;
import com.example.demo.catalog.internal.queries.views.ExcursionTitleRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * Read repository projecting an {@code Excursion} row into an {@link ExcursionRow}, built on the
 * <strong>generated</strong> jOOQ meta-model ({@code EXCURSIONS} — see the {@code jooq-codegen} setup in
 * {@code pom.xml}). It reads the whole excursion row and hands it to the {@link ExcursionRow} transforming
 * constructor.
 *
 * <p>Code generation intentionally emits the plain schema types (enum columns as {@code String}, {@code jsonb}
 * as {@link JSON}); the DB→domain mapping lives in exactly one place — {@link #toView} here — so a schema change
 * never ripples into the build config. Enums are parsed by name and the JSON columns are deserialized with the
 * shared {@link SharedJsonMapper#INSTANCE} (the same mapper Hibernate writes them with). The dynamic filter is
 * <strong>typed</strong> ({@code EXCURSIONS.SUPPLIER_ID.eq(id)}) rather than a {@code :p is null or …} string.
 */
@Repository
@Transactional(readOnly = true)
class ExcursionViewJooqRepository {

    private final DSLContext dsl;

    ExcursionViewJooqRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    Optional<ExcursionRow> findViewById(UUID id) {
        return dsl.selectFrom(EXCURSIONS)
                .where(EXCURSIONS.ID.eq(id))
                .fetchOptional()
                .map(this::toView);
    }

    Optional<ExcursionRow> findViewBySlug(String slug) {
        return dsl.selectFrom(EXCURSIONS)
                .where(EXCURSIONS.SLUG.eq(slug))
                .fetchOptional()
                .map(this::toView);
    }

    /**
     * The naming projection for a set of ids — three columns, one statement, and <em>no</em> publication filter:
     * an admin rule may point at a DRAFT excursion and its title must still resolve. The batch behind
     * {@code ExcursionTitleQueries}, so a page of foreign rows referencing N excursions costs one query rather
     * than N whole-row reads. Unknown ids are simply absent; an empty input never reaches the database.
     */
    List<ExcursionTitleRow> findTitlesByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return dsl.select(EXCURSIONS.ID, EXCURSIONS.SLUG, EXCURSIONS.CONTENT_TITLE)
                .from(EXCURSIONS)
                .where(EXCURSIONS.ID.in(ids))
                .fetch(r -> new ExcursionTitleRow(
                        r.get(EXCURSIONS.ID),
                        r.get(EXCURSIONS.SLUG),
                        titleText(r.get(EXCURSIONS.CONTENT_TITLE))));
    }

    Page<ExcursionRow> searchViews(ExcursionSearch search, Pageable pageable) {
        Condition where = conditions(search);
        List<ExcursionRow> content = dsl.selectFrom(EXCURSIONS)
                .where(where)
                .orderBy(orderBy(pageable))
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch(this::toView);
        return PageableExecutionUtils.getPage(content, pageable, () -> dsl.fetchCount(EXCURSIONS, where));
    }

    /**
     * The dashboard overview — aggregate counts, optionally scoped to a single {@code supplierId} ({@code null}
     * = the whole catalog, for the admin). Three grouped counts (status / type / transfer requirement) each yield
     * a <em>complete</em> enum map (missing groups default to 0), and a single row of conditional aggregates covers
     * the "limited" / "children allowed" flags and the distinct supplier count. {@code total} is the sum of the
     * per-status counts, so no extra {@code count(*)} is issued.
     */
    ExcursionStats stats(UUID supplierId) {
        Condition scope = supplierId == null ? noCondition() : EXCURSIONS.SUPPLIER_ID.eq(supplierId);
        Map<ExcursionStatus, Long> byStatus = countBy(EXCURSIONS.STATUS, ExcursionStatus.class, scope);
        Map<ExcursionType, Long> byType = countBy(EXCURSIONS.TYPE, ExcursionType.class, scope);
        Map<TransferRequirement, Long> byTransfer =
                countBy(EXCURSIONS.TRANSFER_REQUIREMENT, TransferRequirement.class, scope);
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();

        var scalars = dsl.select(
                        DSL.count().filterWhere(EXCURSIONS.IS_LIMITED.isTrue()),
                        DSL.count().filterWhere(EXCURSIONS.CHILDREN_ALLOWED.isTrue()),
                        DSL.countDistinct(EXCURSIONS.SUPPLIER_ID))
                .from(EXCURSIONS)
                .where(scope)
                .fetchOne();

        return new ExcursionStats(total, byStatus, byType, byTransfer,
                scalars.value1().longValue(), scalars.value2().longValue(), scalars.value3().longValue());
    }

    /** {@code GROUP BY} count over an enum-backed (name) column, scoped, seeded so every enum value has an entry. */
    private <E extends Enum<E>> Map<E, Long> countBy(Field<String> column, Class<E> type, Condition scope) {
        Map<E, Long> counts = new EnumMap<>(type);
        for (E value : type.getEnumConstants()) {
            counts.put(value, 0L);
        }
        dsl.select(column, DSL.count())
                .from(EXCURSIONS)
                .where(scope)
                .groupBy(column)
                .fetch()
                .forEach(record -> counts.put(Enum.valueOf(type, record.value1()), record.value2().longValue()));
        return counts;
    }

    /** Dynamic, typed filter — each present criterion adds a condition (enum columns compared by name). */
    private Condition conditions(ExcursionSearch s) {
        Condition where = noCondition();
        if (s.supplierId() != null) {
            where = where.and(EXCURSIONS.SUPPLIER_ID.eq(s.supplierId()));
        }
        if (s.type() != null) {
            where = where.and(EXCURSIONS.TYPE.eq(s.type().name()));
        }
        if (s.transferRequirement() != null) {
            where = where.and(EXCURSIONS.TRANSFER_REQUIREMENT.eq(s.transferRequirement().name()));
        }
        if (s.status() != null) {
            where = where.and(EXCURSIONS.STATUS.eq(s.status().name()));
        }
        if (s.childrenAllowed() != null) {
            where = where.and(EXCURSIONS.CHILDREN_ALLOWED.eq(s.childrenAllowed()));
        }
        Condition byText = textMatch(s);
        if (byText != null) {
            where = where.and(byText);
        }
        return where;
    }

    /**
     * The free-text filter: a {@code title} match (against the {@code content_title} jsonb, any translation)
     * and/or a {@code supplierName} match (against the {@code supplier_excursion_name} column). When both terms
     * are given they are combined with OR; a portal that must not search titles (the supplier portal) simply
     * leaves {@code title} null. Returns {@code null} when neither term is set.
     */
    private static Condition textMatch(ExcursionSearch s) {
        Condition byTitle = isSet(s.title()) ? titleMatches(s.title().trim()) : null;
        Condition bySupplierName = isSet(s.supplierName())
                ? EXCURSIONS.SUPPLIER_EXCURSION_NAME.likeIgnoreCase("%" + s.supplierName().trim() + "%")
                : null;
        if (byTitle != null && bySupplierName != null) {
            return byTitle.or(bySupplierName);
        }
        return byTitle != null ? byTitle : bySupplierName;
    }

    /**
     * Match a term against any translation <em>value</em> of the {@code content_title} jsonb document
     * (case-insensitive). Scoped to {@code -> 'text' … ->> 'value'} — the same shape as
     * {@code LiveExcursionViewJooqRepository#titleMatches} — so the pattern is compared against the title
     * text only, never against JSON keys or language names (Q7: {@code jsonb_each_text} over the whole
     * document matched "english" or "value" on every excursion).
     */
    private static Condition titleMatches(String term) {
        return DSL.condition(
                "exists (select 1 from jsonb_each({0} -> 'text') as t(k, v) where t.v ->> 'value' ilike {1})",
                EXCURSIONS.CONTENT_TITLE, DSL.val("%" + term + "%"));
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * The requested sort followed by stable tiebreakers ({@code created_at desc}, then the unique {@code id}) so
     * paging is deterministic even when {@code pageable} is unsorted or sorts on a non-unique column.
     */
    private List<SortField<?>> orderBy(Pageable pageable) {
        List<SortField<?>> fields = new ArrayList<>();
        pageable.getSort().forEach(order -> {
            Field<?> column = sortColumn(order.getProperty());
            fields.add(order.isAscending() ? column.asc() : column.desc());
        });
        fields.add(EXCURSIONS.CREATED_AT.desc());
        fields.add(EXCURSIONS.ID.asc());
        return fields;
    }

    /**
     * Map a sort property to a persisted column (only real columns are sortable — {@code title} is JSON, so
     * {@code name} sorts by the supplier's own excursion name, the plain-text column the grid also searches;
     * {@code city} stays unsortable: only the uuid is stored, and ordering by it would be meaningless).
     */
    private static Field<?> sortColumn(String property) {
        return switch (property) {
            case "status" -> EXCURSIONS.STATUS;
            case "type" -> EXCURSIONS.TYPE;
            case "createdAt" -> EXCURSIONS.CREATED_AT;
            case "updatedAt" -> EXCURSIONS.UPDATED_AT;
            case "name" -> EXCURSIONS.SUPPLIER_EXCURSION_NAME;
            default -> throw new IllegalArgumentException("Unsortable excursion property: " + property);
        };
    }

    // ── Row → view (enum columns parsed by name; JSON(B) columns deserialized into the domain VOs) ───────

    /**
     * Maps a full {@code excursions} row to an {@link ExcursionRow}. Package-private so the live-excursions read
     * ({@code LiveExcursionViewJooqRepository}) can reuse it when it joins {@code excursions}, keeping the DB→domain
     * mapping in this one place.
     */
    ExcursionRow toView(ExcursionsRecord r) {
        return new ExcursionRow(
                r.get(EXCURSIONS.ID),
                r.get(EXCURSIONS.SLUG),
                enumOf(r.get(EXCURSIONS.TYPE), ExcursionType.class),
                enumOf(r.get(EXCURSIONS.STATUS), ExcursionStatus.class),
                enumOf(r.get(EXCURSIONS.TRANSFER_REQUIREMENT), TransferRequirement.class),
                enumOf(r.get(EXCURSIONS.CONFIRMATION_MODE),
                        com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode.class),
                enumOf(r.get(EXCURSIONS.COST_CURRENCY), Currency.class),
                r.get(EXCURSIONS.SUPPLIER_ID),
                r.get(EXCURSIONS.SUPPLIER_EXCURSION_NAME),
                r.get(EXCURSIONS.CITY_ID),
                r.get(EXCURSIONS.ZONE_ID),
                Boolean.TRUE.equals(r.get(EXCURSIONS.IS_LIMITED)),
                readJson(r.get(EXCURSIONS.GUIDE_LANGUAGES), new TypeReference<Set<Language>>() {}),
                r.get(EXCURSIONS.COVER_IMAGE_ID),
                readJson(r.get(EXCURSIONS.IMAGES), new TypeReference<Set<MediaItem>>() {}),
                readJson(r.get(EXCURSIONS.VIDEOS), new TypeReference<Set<MediaItem>>() {}),
                readJson(r.get(EXCURSIONS.CONTENT_TITLE), Title.class),
                readJson(r.get(EXCURSIONS.CONTENT_SHORT_DESCRIPTION), ShortDescription.class),
                readJson(r.get(EXCURSIONS.CONTENT_LONG_DESCRIPTION), LongDescription.class),
                readJson(r.get(EXCURSIONS.CONTENT_MEETING_POINT), MeetingPoint.class),
                readJson(r.get(EXCURSIONS.CONTENT_HIGHLIGHTS), Highlights.class),
                readJson(r.get(EXCURSIONS.CONTENT_ITINERARY), Itinerary.class),
                readJson(r.get(EXCURSIONS.CONTENT_LANGUAGES), new TypeReference<Set<Language>>() {}),
                readJson(r.get(EXCURSIONS.APPROVED_LOCALES), new TypeReference<Set<Language>>() {}),
                Boolean.TRUE.equals(r.get(EXCURSIONS.CHILDREN_ALLOWED)),
                r.get(EXCURSIONS.MIN_AGE),
                r.get(EXCURSIONS.MIN_PAX),
                r.get(EXCURSIONS.MAX_PAX),
                r.get(EXCURSIONS.DURATION_MINUTES),
                readJson(r.get(EXCURSIONS.CATEGORY_IDS), new TypeReference<Set<UUID>>() {}),
                readJson(r.get(EXCURSIONS.TAG_IDS), new TypeReference<Set<UUID>>() {}),
                readJson(r.get(EXCURSIONS.INFO_ITEM_IDS), new TypeReference<Set<UUID>>() {}),
                readJson(r.get(EXCURSIONS.CUSTOM_INFO_ITEMS), new TypeReference<List<CustomInfoItem>>() {}),
                readJson(r.get(EXCURSIONS.REVIEW_POINT_IDS), new TypeReference<Set<UUID>>() {}),
                readJson(r.get(EXCURSIONS.BOOKING_FIELDS), new TypeReference<List<BookingFieldAssignment>>() {}),
                readJson(r.get(EXCURSIONS.BOOKING_FIELD_AMENDMENT), BookingFieldAmendment.class),
                readJson(r.get(EXCURSIONS.CATEGORY_ORDER), new TypeReference<List<UUID>>() {}),
                readJson(r.get(EXCURSIONS.INFO_ITEM_ORDER), new TypeReference<List<UUID>>() {}),
                readJson(r.get(EXCURSIONS.REVIEW_POINT_ORDER), new TypeReference<List<UUID>>() {}),
                readJson(r.get(EXCURSIONS.CANCELLATION_POLICY), CancellationPolicy.class),
                readJson(r.get(EXCURSIONS.CHILDREN_POLICIES), new TypeReference<List<ChildrenPolicy>>() {}),
                readJson(r.get(EXCURSIONS.AREA_TRANSFERS), new TypeReference<Set<AreaTransfer>>() {}),
                r.get(EXCURSIONS.REJECTION_NOTE),
                r.get(EXCURSIONS.UNPUBLISH_REASON),
                r.get(EXCURSIONS.PUBLISHED_BY),
                instant(r.get(EXCURSIONS.PUBLISHED_AT)),
                r.get(EXCURSIONS.CREATED_BY),
                enumOf(r.get(EXCURSIONS.CREATED_BY_ROLE), CreatorRole.class),
                instant(r.get(EXCURSIONS.CREATED_AT)),
                instant(r.get(EXCURSIONS.UPDATED_AT)));
    }

    private static <E extends Enum<E>> E enumOf(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    /**
     * {@code content_title} jsonb → the flat per-language map, through the very mapping {@link #toView} applies to
     * the same column — the naming projection must not drift from the full row's title.
     */
    private Translated<String> titleText(JSON value) {
        Title title = readJson(value, Title.class);
        return title == null ? null : ExcursionRow.mapStrings(title.text(), Title.Value::value);
    }

    private <T> T readJson(JSON value, Class<T> type) {
        return value == null ? null : SharedJsonMapper.INSTANCE.readValue(value.data(), type);
    }

    private <T> T readJson(JSON value, TypeReference<T> type) {
        return value == null ? null : SharedJsonMapper.INSTANCE.readValue(value.data(), type);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
