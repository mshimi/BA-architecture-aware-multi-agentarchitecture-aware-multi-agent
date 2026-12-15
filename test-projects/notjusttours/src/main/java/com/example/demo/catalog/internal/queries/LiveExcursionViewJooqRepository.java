package com.example.demo.catalog.internal.queries;

import static com.example.demo.catalog.internal.queries.jooq.Tables.EXCURSIONS;
import static com.example.demo.catalog.internal.queries.jooq.Tables.LIVE_EXCURSIONS;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch.DurationRange;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch.PriceRange;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch.TitleFilter;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort;
import com.example.demo.catalog.internal.queries.inputs.LocationContext;
import com.example.demo.catalog.internal.queries.jooq.tables.records.LiveExcursionsRecord;
import com.example.demo.catalog.internal.queries.views.DestinationCount;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.queries.views.LiveExcursionRow;
import com.example.demo.catalog.internal.queries.views.SitemapExcursion;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read repository projecting {@code live_excursions} rows into {@link LiveExcursionDetail}s — same design as the
 * other catalog read repos (e.g. {@code ConfigViewJooqRepository}): a jOOQ {@link DSLContext} over the generated
 * {@code Tables.LIVE_EXCURSIONS} meta-model, mapping each row in one place.
 *
 * <p>The projection is intentionally minimal, so every read <strong>joins the parent {@code excursions} row</strong>
 * (on {@code live_excursions.excursion_id = excursions.id}) and returns <em>both</em>: the whole {@code ExcursionRow}
 * (mapped by reusing {@link ExcursionViewJooqRepository#toView} — keeping the excursion DB→domain mapping in one
 * place) beside the {@link LiveExcursionRow} live projection. The joined record is split per table with
 * {@link Record#into(org.jooq.Table)}.
 *
 * <p>The listing filters ({@link #searchViews}) are a typed, dynamic {@code WHERE}: scalar columns compared directly,
 * and the {@code jsonb} array columns via Postgres' membership/containment <em>operators</em> ({@code ?} — escaped
 * as {@code ??} in the jOOQ templates — {@code ?|} and {@code @>}), the only forms a GIN index can serve (Q15).
 * Prices sort/filter on the <em>effective</em> from-price ({@code coalesce(offer, list)}); the popularity
 * columns are the displayed ("fake") figures.
 *
 * <p><strong>The paged listing is card-scoped (Q14):</strong> {@link #searchViews} selects only the ~20 columns the
 * card mappers read (identity, title, short description, category ids, cancellation, card scalars + the whole live
 * row), so the heavy editorial documents (long description, itinerary, highlights, media sets, booking fields,
 * policies) are neither fetched nor deserialized per card. The unselected {@link com.example.demo.catalog.internal
 * .queries.views.ExcursionRow ExcursionRow} fields read as {@code null} on those rows — the by-slug/by-id detail
 * reads keep the full {@code selectFrom}.
 */
@Repository
@Transactional(readOnly = true)
class LiveExcursionViewJooqRepository {

    private final DSLContext dsl;
    private final ExcursionViewJooqRepository excursionViews;
    private final Clock clock;

    LiveExcursionViewJooqRepository(DSLContext dsl, ExcursionViewJooqRepository excursionViews, Clock clock) {
        this.dsl = dsl;
        this.excursionViews = excursionViews;
        this.clock = clock;
    }

    /**
     * The <em>live</em> storefront detail for a {@code slug} — the whole excursion row plus its live projection — or
     * empty if no excursion is currently live under it. Filters to the single {@link State#LIVE} row (a slug can
     * have many {@code REMOVED} history rows beside at most one live).
     */
    Optional<LiveExcursionDetail> findViewBySlug(String slug) {
        return dsl.selectFrom(LIVE_EXCURSIONS
                        .join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(LIVE_EXCURSIONS.SLUG.eq(slug))
                .and(LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()))
                .fetchOptional(this::toDetail);
    }

    /**
     * The <em>live</em> storefront detail for an {@code excursionId} — the whole excursion row plus its live
     * projection — or empty if the excursion is not currently live. As {@link #findViewBySlug} but joined on the
     * excursion id, filtered to the single {@link State#LIVE} row.
     */
    Optional<LiveExcursionDetail> findViewByExcursionId(UUID excursionId) {
        return dsl.selectFrom(LIVE_EXCURSIONS
                        .join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(LIVE_EXCURSIONS.EXCURSION_ID.eq(excursionId))
                .and(LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()))
                .fetchOptional(this::toDetail);
    }

    /**
     * A page of live storefront details ({@link LiveExcursionDetail}) matching the {@link LiveExcursionSearch}
     * filters, ordered by {@code sort} (its {@link LiveExcursionSort#orders() orders} — primary first, the rest
     * tiebreakers; {@link LiveExcursionSort#empty() empty} ⇒ the default order) and paged by {@code pageable}. Only
     * {@link State#LIVE} rows are considered.
     */
    Page<LiveExcursionDetail> searchViews(LiveExcursionSearch search, LiveExcursionSort sort,
            LocationContext context, Pageable pageable) {
        Condition where = LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()).and(conditions(search));

        List<LiveExcursionDetail> content = dsl
                .select(cardFields())
                .from(LIVE_EXCURSIONS.join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(where)
                .orderBy(orderBy(sort, context))
                .limit(pageable.getPageSize())
                .offset((int) pageable.getOffset())
                .fetch(this::toDetail);

        return PageableExecutionUtils.getPage(content, pageable, () -> dsl
                .selectCount()
                .from(LIVE_EXCURSIONS)
                .join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID))
                .where(where)
                .fetchOne(0, long.class));
    }

    /**
     * The card-scoped column list (Q14): the whole live row plus exactly the {@code excursions} columns the two
     * card mappers ({@code StorefrontExcursionMapper.liveCards}, {@code ExcursionViewMapper.liveSummariesForAdmin})
     * read — the summary scalars, the title/short-description documents, category ids and the cancellation policy.
     * Everything else on {@code ExcursionRow} stays {@code null} for these rows.
     *
     * <p>Deliberately absent: the info block — both {@code info_item_ids} <em>and</em> {@code custom_info_items}.
     * Cards do not show it, and {@code toView} turns an unselected column into an empty collection rather than
     * failing, so if a card mapper ever starts calling {@code infoItems(...)} it would silently render an empty list
     * until <strong>both</strong> columns are added here. The detail reads ({@link #findViewBySlug},
     * {@link #findViewByExcursionId}) use {@code selectFrom} and are unaffected.
     */
    private static List<Field<?>> cardFields() {
        List<Field<?>> fields = new ArrayList<>(List.of(LIVE_EXCURSIONS.fields()));
        fields.addAll(List.of(
                EXCURSIONS.ID, EXCURSIONS.SLUG, EXCURSIONS.CONTENT_TITLE, EXCURSIONS.TYPE, EXCURSIONS.STATUS,
                EXCURSIONS.TRANSFER_REQUIREMENT, EXCURSIONS.COST_CURRENCY, EXCURSIONS.SUPPLIER_ID,
                EXCURSIONS.CITY_ID, EXCURSIONS.ZONE_ID, EXCURSIONS.IS_LIMITED, EXCURSIONS.CONTENT_LANGUAGES,
                EXCURSIONS.APPROVED_LOCALES,
                EXCURSIONS.CHILDREN_ALLOWED, EXCURSIONS.MIN_PAX, EXCURSIONS.MAX_PAX, EXCURSIONS.DURATION_MINUTES,
                EXCURSIONS.COVER_IMAGE_ID, EXCURSIONS.CREATED_AT, EXCURSIONS.CONTENT_SHORT_DESCRIPTION,
                EXCURSIONS.CATEGORY_IDS, EXCURSIONS.CATEGORY_ORDER, EXCURSIONS.CANCELLATION_POLICY));
        return fields;
    }

    /**
     * The homepage destinations: each city with any {@link State#LIVE} excursion, and how many, most first (a stable
     * city-id tiebreaker), capped at {@code limit}. Groups the live projection joined to its parent {@code excursions}
     * row by {@code excursions.city_id} — {@code live_excursions} has no geo columns — skipping rows with no city. The
     * geography name / country / cover image are resolved from the {@code cityId} elsewhere.
     */
    List<DestinationCount> destinationsByCity(int limit) {
        Field<Integer> liveCount = DSL.count();
        return dsl
                .select(EXCURSIONS.CITY_ID, liveCount)
                .from(LIVE_EXCURSIONS.join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()).and(EXCURSIONS.CITY_ID.isNotNull()))
                .groupBy(EXCURSIONS.CITY_ID)
                .orderBy(liveCount.desc(), EXCURSIONS.CITY_ID.asc())
                .limit(limit)
                .fetch(r -> new DestinationCount(r.get(EXCURSIONS.CITY_ID), r.get(liveCount)));
    }

    // ── Filters → typed WHERE (each present criterion adds an AND-ed condition) ──────────────────────────

    /** Complete, deterministic public URL feed, independent of the personalized 20-card listing. */
    List<SitemapExcursion> sitemapExcursions() {
        return dsl.select(LIVE_EXCURSIONS.SLUG, EXCURSIONS.UPDATED_AT,
                        EXCURSIONS.CONTENT_LANGUAGES, EXCURSIONS.APPROVED_LOCALES)
                .from(LIVE_EXCURSIONS.join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()))
                .orderBy(LIVE_EXCURSIONS.SLUG.asc())
                .fetch(r -> new SitemapExcursion(r.get(LIVE_EXCURSIONS.SLUG),
                        r.get(EXCURSIONS.UPDATED_AT) == null ? null
                                : r.get(EXCURSIONS.UPDATED_AT).toInstant(),
                        com.example.demo.catalog.internal.queries.views.ExcursionRow.readyLocaleCodes(
                                json(r.get(EXCURSIONS.CONTENT_LANGUAGES)),
                                json(r.get(EXCURSIONS.APPROVED_LOCALES)))));
    }

    private static Set<Language> json(org.jooq.JSON column) {
        if (column == null) {
            return java.util.Set.of();
        }
        Language[] values = SharedJsonMapper.INSTANCE.readValue(column.data(), Language[].class);
        return values == null ? java.util.Set.of() : java.util.Set.of(values);
    }

    /**
     * Cities ever published, including temporarily empty destinations. Removed projection history
     * never inflates the live count. Never-published drafts create no URLs.
     */
    List<DestinationCount> destinationDirectory() {
        Field<Integer> liveCount = DSL.countDistinct(LIVE_EXCURSIONS.EXCURSION_ID)
                .filterWhere(LIVE_EXCURSIONS.STATE.eq(State.LIVE.name()));
        return dsl.select(EXCURSIONS.CITY_ID, liveCount)
                .from(LIVE_EXCURSIONS.join(EXCURSIONS).on(LIVE_EXCURSIONS.EXCURSION_ID.eq(EXCURSIONS.ID)))
                .where(EXCURSIONS.CITY_ID.isNotNull())
                .groupBy(EXCURSIONS.CITY_ID)
                .orderBy(EXCURSIONS.CITY_ID.asc())
                .fetch(r -> new DestinationCount(r.get(EXCURSIONS.CITY_ID), r.get(liveCount)));
    }

    private Condition conditions(LiveExcursionSearch s) {
        Condition where = DSL.noCondition();
        if (s.title() != null) {
            where = where.and(titleMatches(s.title()));
        }
        if (s.guideLanguages() != null) {
            where = where.and(jsonbExistsAny(EXCURSIONS.GUIDE_LANGUAGES, enumNames(s.guideLanguages())));
        }
        if (s.contentLanguage() != null) {
            where = where.and(jsonbExists(EXCURSIONS.CONTENT_LANGUAGES, s.contentLanguage().name()));
        }
        if (s.categoryIds() != null) {
            where = where.and(jsonbExistsAny(EXCURSIONS.CATEGORY_IDS, uuidStrings(s.categoryIds())));
        }
        if (s.offersTransfer() != null) {
            where = where.and(transferOffered(s.offersTransfer()));
        }
        if (s.transferAreaIds() != null) {
            where = where.and(transferForAreasOrUnavailable(s.transferAreaIds()));
        }
        if (s.cityId() != null) {
            where = where.and(EXCURSIONS.CITY_ID.eq(s.cityId()));
        }
        if (s.type() != null) {
            where = where.and(EXCURSIONS.TYPE.eq(s.type().name()));
        }
        if (s.supplierId() != null) {
            where = where.and(EXCURSIONS.SUPPLIER_ID.eq(s.supplierId()));
        }
        if (s.priceRange() != null) {
            where = where.and(priceWithin(s.priceRange()));
        }
        if (s.durationRange() != null) {
            where = where.and(durationWithin(s.durationRange()));
        }
        if (s.availableOn() != null) {
            where = where.and(sellableOn(s.availableOn()));
        }
        if (s.hasOffer() != null) {
            where = where.and(s.hasOffer()
                    ? LIVE_EXCURSIONS.FROM_PRICE_OFFER_AMOUNT.isNotNull()
                    : LIVE_EXCURSIONS.FROM_PRICE_OFFER_AMOUNT.isNull());
        }
        if (s.childrenAllowed() != null) {
            where = where.and(EXCURSIONS.CHILDREN_ALLOWED.eq(s.childrenAllowed()));
        }
        if (s.slugs() != null) {
            where = where.and(LIVE_EXCURSIONS.SLUG.in(s.slugs()));
        }
        return where;
    }

    /** Case-insensitive title "contains": scoped to one language's {@code value}, or across any translation. */
    private static Condition titleMatches(TitleFilter title) {
        Field<String> pattern = DSL.val("%" + title.term() + "%");
        if (title.hasLanguage()) {
            return DSL.condition("{0} -> 'text' -> {1} ->> 'value' ilike {2}",
                    EXCURSIONS.CONTENT_TITLE, DSL.val(title.language().name()), pattern);
        }
        return DSL.condition(
                "exists (select 1 from jsonb_each({0} -> 'text') as t(k, v) where t.v ->> 'value' ilike {1})",
                EXCURSIONS.CONTENT_TITLE, pattern);
    }

    /** {@code true} ⇒ transfer offered (OPTIONAL/REQUIRED); {@code false} ⇒ UNAVAILABLE. */
    private static Condition transferOffered(boolean offered) {
        return offered
                ? EXCURSIONS.TRANSFER_REQUIREMENT.in(
                        TransferRequirement.OPTIONAL.name(), TransferRequirement.REQUIRED.name())
                : EXCURSIONS.TRANSFER_REQUIREMENT.eq(TransferRequirement.UNAVAILABLE.name());
    }

    /** Has an area transfer for any of {@code areaIds}, or needs no transfer at all (UNAVAILABLE). */
    private static Condition transferForAreasOrUnavailable(Set<UUID> areaIds) {
        Condition servesAnArea = DSL.condition(
                "exists (select 1 from jsonb_array_elements({0}) as t(elem) where t.elem ->> 'areaId' = any({1}))",
                EXCURSIONS.AREA_TRANSFERS, DSL.val(uuidStrings(areaIds)));
        return servesAnArea.or(EXCURSIONS.TRANSFER_REQUIREMENT.eq(TransferRequirement.UNAVAILABLE.name()));
    }

    /** The effective from-price falls within the (open-ended) range. */
    private static Condition priceWithin(PriceRange range) {
        Field<BigDecimal> price = effectivePrice();
        Condition c = DSL.noCondition();
        if (range.min() != null) {
            c = c.and(price.ge(range.min()));
        }
        if (range.max() != null) {
            c = c.and(price.le(range.max()));
        }
        return c;
    }

    /** The excursion's duration (minutes) falls within the (open-ended) range. */
    private static Condition durationWithin(DurationRange range) {
        Field<Integer> duration = EXCURSIONS.DURATION_MINUTES;
        Condition c = DSL.noCondition();
        if (range.minMinutes() != null) {
            c = c.and(duration.ge(range.minMinutes()));
        }
        if (range.maxMinutes() != null) {
            c = c.and(duration.le(range.maxMinutes()));
        }
        return c;
    }

    /**
     * The excursion is sellable on {@code date}: the date is among the live projection's precomputed
     * {@code sellable_dates} (a jsonb array of ISO dates, refreshed by the recompute). Containment
     * ({@code @>}) rather than {@code jsonb_exists(...)} — Postgres matches indexes to <em>operators</em>,
     * so only this form can use the GIN index on the column (Q15). A null array (not yet recomputed)
     * matches nothing.
     */
    private static Condition sellableOn(LocalDate date) {
        return DSL.condition("{0} @> to_jsonb({1}::text)",
                LIVE_EXCURSIONS.SELLABLE_DATES, DSL.val(date.toString()));
    }

    /**
     * {@code jsonb ? value} — is {@code value} an element of the jsonb array column? Operator form
     * ({@code ??} is jOOQ's escape for a literal {@code ?}) so a GIN index on the column is usable —
     * the {@code jsonb_exists(...)} function equivalent never is (Q15).
     */
    private static Condition jsonbExists(Field<?> column, String value) {
        return DSL.condition("{0} ?? {1}", column, DSL.val(value));
    }

    /** {@code jsonb ?| values} — does the jsonb array column contain any of {@code values}? Operator form (Q15). */
    private static Condition jsonbExistsAny(Field<?> column, String[] values) {
        return DSL.condition("{0} ??| {1}", column, DSL.val(values));
    }

    // ── Sort → order-by (a visitor's relevance leads when present; default: most recently live first;
    //    a stable id tiebreaker is always appended) ─────────────────────────────────────────────────────

    private static List<SortField<?>> orderBy(LiveExcursionSort sort, LocationContext context) {
        List<SortField<?>> fields = new ArrayList<>();
        if (context != null) {
            fields.add(relevanceScore(context).desc()); // most reachable for the visitor first
        }
        for (LiveExcursionSort.Order order : sort.orders()) {
            fields.add(sortField(order));
        }
        if (fields.isEmpty()) {
            fields.add(LIVE_EXCURSIONS.LIVE_AT.desc().nullsLast());
        }
        fields.add(LIVE_EXCURSIONS.ID.asc());
        return fields;
    }

    /**
     * A proximity score for the visitor's {@link LocationContext}: a transfer <em>from their hotel area</em> (+100)
     * beats <em>their own city</em> (+50) beats a <em>nearby city</em> (+20); an excursion can accumulate more than
     * one. Used as the leading {@code ORDER BY} so the most reachable excursions rank first, with the requested
     * {@link LiveExcursionSort} (e.g. booking count for a top-sellers rail) breaking ties.
     */
    private static Field<Integer> relevanceScore(LocationContext context) {
        Field<Integer> fromArea = context.areaId() == null ? DSL.inline(0)
                : DSL.when(transferForArea(context.areaId()), DSL.inline(100)).otherwise(DSL.inline(0));
        Field<Integer> sameCity = context.cityId() == null ? DSL.inline(0)
                : DSL.when(EXCURSIONS.CITY_ID.eq(context.cityId()), DSL.inline(50)).otherwise(DSL.inline(0));
        Field<Integer> nearCity = context.nearbyCityIds().isEmpty() ? DSL.inline(0)
                : DSL.when(EXCURSIONS.CITY_ID.in(context.nearbyCityIds()), DSL.inline(20)).otherwise(DSL.inline(0));
        return fromArea.plus(sameCity).plus(nearCity);
    }

    /** Whether the excursion offers a transfer from {@code areaId} (its {@code area_transfers} include it). */
    private static Condition transferForArea(UUID areaId) {
        return DSL.condition(
                "exists (select 1 from jsonb_array_elements({0}) as t(elem) where t.elem ->> 'areaId' = {1})",
                EXCURSIONS.AREA_TRANSFERS, DSL.val(areaId.toString()));
    }

    private static SortField<?> sortField(LiveExcursionSort.Order order) {
        Field<?> column = switch (order.field()) {
            case PRICE -> sortPriceBase(); // normalised to one currency — the native from_price_amount can't compare cross-currency
            // Curated padding + earned bookings — the display figure (LiveExcursionRow.displayBookingCount),
            // so "most popular" ranks by exactly the number printed on the card.
            case BOOKING_COUNT -> LIVE_EXCURSIONS.FAKE_BOOKING_COUNT.plus(LIVE_EXCURSIONS.REAL_BOOKING_COUNT);
            // The review sorts follow the DISPLAY rule (LiveExcursionRow.displayReviewCount): real once a
            // complete real aggregate exists (count AND average), curated until then — so the order always
            // matches the figures on the cards.
            case REVIEW_COUNT -> DSL.when(
                            LIVE_EXCURSIONS.REAL_REVIEW_COUNT.gt(0).and(LIVE_EXCURSIONS.REAL_AVERAGE_RATING.isNotNull()),
                            LIVE_EXCURSIONS.REAL_REVIEW_COUNT)
                    .otherwise(LIVE_EXCURSIONS.FAKE_REVIEW_COUNT);
            case RATING -> DSL.when(
                            LIVE_EXCURSIONS.REAL_REVIEW_COUNT.gt(0).and(LIVE_EXCURSIONS.REAL_AVERAGE_RATING.isNotNull()),
                            LIVE_EXCURSIONS.REAL_AVERAGE_RATING)
                    .otherwise(LIVE_EXCURSIONS.FAKE_AVERAGE_RATING);
            case DURATION -> EXCURSIONS.DURATION_MINUTES;
        };
        SortField<?> sortField =
                order.direction() == LiveExcursionSort.Direction.ASC ? column.asc() : column.desc();
        return sortField.nullsLast();
    }

    /** The price shown on the card: the after-offer amount when an offer applies, otherwise the list amount. */
    private static Field<BigDecimal> effectivePrice() {
        return DSL.coalesce(LIVE_EXCURSIONS.FROM_PRICE_OFFER_AMOUNT, LIVE_EXCURSIONS.FROM_PRICE_AMOUNT);
    }

    /**
     * The cross-currency PRICE sort key — the effective from-price normalised to one base currency by the recompute.
     * The native {@code from_price_amount} values are each in their own excursion's cost currency, so they can't be
     * ordered directly.
     */
    private static Field<BigDecimal> sortPriceBase() {
        return LIVE_EXCURSIONS.FROM_PRICE_BASE_AMOUNT;
    }

    private static String[] enumNames(Set<Language> languages) {
        return languages.stream().map(Language::name).toArray(String[]::new);
    }

    private static String[] uuidStrings(Set<UUID> ids) {
        return ids.stream().map(UUID::toString).toArray(String[]::new);
    }

    // ── Row → view ──────────────────────────────────────────────────────────────────────────────────────

    /** Split the joined record into its two tables and map each with its own mapper. */
    private LiveExcursionDetail toDetail(Record r) {
        return new LiveExcursionDetail(
                excursionViews.toView(r.into(EXCURSIONS)),
                toRow(r.into(LIVE_EXCURSIONS), r.get(EXCURSIONS.ZONE_ID)));
    }

    private LiveExcursionRow toRow(LiveExcursionsRecord r, String zoneId) {
        return new LiveExcursionRow(
                r.getId(),
                r.getExcursionId(),
                r.getSlug(),
                enumOf(r.getExcursionType(), ExcursionType.class),
                enumOf(r.getTransferRequirement(), TransferRequirement.class),
                confirmationModeOrDefault(r.getConfirmationMode()),
                enumOf(r.getState(), State.class),
                enumOf(r.getFromPriceCurrency(), Currency.class),
                r.getFromPriceAmount(),
                r.getFromPriceOfferAmount(),
                enumOf(r.getFromPriceOfferKind(), OfferKind.class),
                intOr0(r.getFakeBookingCount()),
                intOr0(r.getRealBookingCount()),
                intOr0(r.getFakeReviewCount()),
                intOr0(r.getRealReviewCount()),
                r.getFakeAverageRating(),
                r.getRealAverageRating(),
                instant(r.getLiveAt()),
                instant(r.getRemovedAt()),
                hasUpcomingDeparture(r, zoneId));
    }

    /** Projection-level availability, not a promise about every date or remaining seats. */
    private boolean hasUpcomingDeparture(LiveExcursionsRecord r, String zoneId) {
        if (!State.LIVE.name().equals(r.getState()) || r.getSellableDates() == null) return false;
        ZoneId zone = zoneId == null ? ZoneOffset.UTC : ZoneId.of(zoneId);
        LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
        String[] dates = SharedJsonMapper.INSTANCE.readValue(r.getSellableDates().data(), String[].class);
        if (dates == null) return false;
        return java.util.Arrays.stream(dates).filter(java.util.Objects::nonNull)
                .map(LocalDate::parse).anyMatch(date -> !date.isBefore(today));
    }

    private static <E extends Enum<E>> E enumOf(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    /** A row minted before the column existed reads as INSTANT — exactly what every excursion was then. */
    private static com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode
            confirmationModeOrDefault(String value) {
        return value == null
                ? com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode.INSTANT
                : com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode.valueOf(value);
    }

    /** A nullable count column reads back as 0 — matching {@code SocialProof}'s primitive-int, zero-default fields. */
    private static int intOr0(Integer value) {
        return value == null ? 0 : value;
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
