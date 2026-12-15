package com.example.demo.catalog.internal.queries;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.content.Highlights;
import com.example.demo.catalog.internal.domain.excursion.content.Itinerary;
import com.example.demo.catalog.internal.domain.excursion.content.LongDescription;
import com.example.demo.catalog.internal.domain.excursion.content.MeetingPoint;
import com.example.demo.catalog.internal.domain.excursion.content.ShortDescription;
import com.example.demo.catalog.internal.domain.excursion.content.Title;
import com.example.demo.catalog.internal.queries.views.AreaTransferLogRow;
import com.example.demo.catalog.internal.queries.views.CancellationPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ChildrenPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ContentLogRow;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * Read repository over the catalog's four append-only history tables — content versions, area-transfer rules,
 * cancellation policies, children policies. Plain-SQL jOOQ ({@code field}/{@code table}): the log tables are
 * deliberately outside the generated meta-model (they are event-written side records, not aggregates the read
 * side joins against), so the DB→view mapping is self-contained here. Every history is per-excursion and small
 * (one row per version/rule/policy ever), so the reads are unpaged, newest-first lists. JSON(B) snapshot columns
 * are deserialized with the shared {@link SharedJsonMapper} — the same mapper Hibernate writes them with.
 */
@Repository
@Transactional(readOnly = true)
class LogViewJooqRepository {

    private static final Table<Record> CONTENT_LOG = table("excursion_content_log_entries");
    private static final Table<Record> AREA_TRANSFER_LOG = table("area_transfer_log_entries");
    private static final Table<Record> CANCELLATION_LOG = table("cancellation_policy_log_entries");
    private static final Table<Record> CHILDREN_LOG = table("children_policy_log_entries");

    // Columns shared by all four tables.
    private static final Field<UUID> ID = field("id", UUID.class);
    private static final Field<UUID> EXCURSION_ID = field("excursion_id", UUID.class);
    private static final Field<OffsetDateTime> CREATED_AT = field("created_at", OffsetDateTime.class);
    private static final Field<OffsetDateTime> DEACTIVATED_AT = field("deactivated_at", OffsetDateTime.class);
    private static final Field<String> STATE = field("state", String.class);
    private static final Field<String> POLICY_NAME = field("policy_name", String.class);

    private final DSLContext dsl;

    LogViewJooqRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Every content version of the excursion, newest first — the first row is the content as it stands now. */
    List<ContentLogRow> contentHistory(UUID excursionId) {
        Field<JSON> title = field("content_title", JSON.class);
        Field<JSON> shortDescription = field("content_short_description", JSON.class);
        Field<JSON> longDescription = field("content_long_description", JSON.class);
        Field<JSON> meetingPoint = field("content_meeting_point", JSON.class);
        Field<JSON> highlights = field("content_highlights", JSON.class);
        Field<JSON> itinerary = field("content_itinerary", JSON.class);
        Field<JSON> languages = field("content_languages", JSON.class);
        return dsl.select(ID, EXCURSION_ID, title, shortDescription, longDescription, meetingPoint,
                        highlights, itinerary, languages, CREATED_AT)
                .from(CONTENT_LOG)
                .where(EXCURSION_ID.eq(excursionId))
                .orderBy(CREATED_AT.desc(), ID.asc())
                .fetch(r -> ContentLogRow.of(
                        r.get(ID),
                        r.get(EXCURSION_ID),
                        readJson(r.get(title), Title.class),
                        readJson(r.get(shortDescription), ShortDescription.class),
                        readJson(r.get(longDescription), LongDescription.class),
                        readJson(r.get(meetingPoint), MeetingPoint.class),
                        readJson(r.get(highlights), Highlights.class),
                        readJson(r.get(itinerary), Itinerary.class),
                        readJson(r.get(languages), new TypeReference<Set<Language>>() {}),
                        instant(r.get(CREATED_AT))));
    }

    /** Every transfer rule that has ever existed on the excursion, newest first, removed rules included. */
    List<AreaTransferLogRow> areaTransferHistory(UUID excursionId) {
        Field<UUID> areaId = field("area_id", UUID.class);
        Field<Integer> earliest = field("earliest_minutes", Integer.class);
        Field<Integer> latest = field("latest_minutes", Integer.class);
        Field<BigDecimal> costAmount = field("cost_amount", BigDecimal.class);
        Field<String> costCurrency = field("cost_currency", String.class);
        return dsl.select(ID, EXCURSION_ID, areaId, earliest, latest, costAmount, costCurrency,
                        STATE, CREATED_AT, DEACTIVATED_AT)
                .from(AREA_TRANSFER_LOG)
                .where(EXCURSION_ID.eq(excursionId))
                .orderBy(CREATED_AT.desc(), ID.asc())
                .fetch(r -> new AreaTransferLogRow(
                        r.get(ID),
                        r.get(EXCURSION_ID),
                        r.get(areaId),
                        r.get(earliest),
                        r.get(latest),
                        r.get(costAmount),
                        enumOf(r.get(costCurrency), Currency.class),
                        active(r.get(STATE)),
                        instant(r.get(CREATED_AT)),
                        instant(r.get(DEACTIVATED_AT))));
    }

    /** Every cancellation policy that has ever been set on the excursion, newest first, replaced ones included. */
    List<CancellationPolicyLogRow> cancellationPolicyHistory(UUID excursionId) {
        Field<String> notes = field("notes", String.class);
        Field<JSON> tiers = field("tiers", JSON.class);
        return dsl.select(ID, EXCURSION_ID, POLICY_NAME, notes, tiers, STATE, CREATED_AT, DEACTIVATED_AT)
                .from(CANCELLATION_LOG)
                .where(EXCURSION_ID.eq(excursionId))
                .orderBy(CREATED_AT.desc(), ID.asc())
                .fetch(r -> new CancellationPolicyLogRow(
                        r.get(ID),
                        r.get(EXCURSION_ID),
                        r.get(POLICY_NAME),
                        r.get(notes),
                        mapTiers(readJson(r.get(tiers), new TypeReference<List<CancellationTier>>() {})),
                        active(r.get(STATE)),
                        instant(r.get(CREATED_AT)),
                        instant(r.get(DEACTIVATED_AT))));
    }

    /** Every children policy that has ever been added to the excursion, newest first, removed ones included. */
    List<ChildrenPolicyLogRow> childrenPolicyHistory(UUID excursionId) {
        Field<String> usage = field("policy_usage", String.class);
        Field<JSON> bands = field("bands", JSON.class);
        return dsl.select(ID, EXCURSION_ID, POLICY_NAME, usage, bands, STATE, CREATED_AT, DEACTIVATED_AT)
                .from(CHILDREN_LOG)
                .where(EXCURSION_ID.eq(excursionId))
                .orderBy(CREATED_AT.desc(), ID.asc())
                .fetch(r -> new ChildrenPolicyLogRow(
                        r.get(ID),
                        r.get(EXCURSION_ID),
                        r.get(POLICY_NAME),
                        enumOf(r.get(usage), ChildrenPolicyUsage.class),
                        mapBands(readJson(r.get(bands), new TypeReference<List<ChildAgeBand>>() {})),
                        active(r.get(STATE)),
                        instant(r.get(CREATED_AT)),
                        instant(r.get(DEACTIVATED_AT))));
    }

    // ── Value mapping (domain snapshot types → the read types the excursion detail already serves) ────────

    private static List<ExcursionRow.Cancellation.Tier> mapTiers(List<CancellationTier> tiers) {
        if (tiers == null) {
            return List.of();
        }
        return tiers.stream()
                .map(t -> new ExcursionRow.Cancellation.Tier(t.hoursBeforeDeparture(), t.refundPercent()))
                .toList();
    }

    private static List<ExcursionRow.ChildrenPolicy.AgeBand> mapBands(List<ChildAgeBand> bands) {
        if (bands == null) {
            return List.of();
        }
        return bands.stream()
                .map(b -> new ExcursionRow.ChildrenPolicy.AgeBand(b.label(), b.ageFrom(), b.ageTo(), b.percentage()))
                .toList();
    }

    private static boolean active(String state) {
        return "ACTIVE".equals(state);
    }

    private static <E extends Enum<E>> E enumOf(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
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
