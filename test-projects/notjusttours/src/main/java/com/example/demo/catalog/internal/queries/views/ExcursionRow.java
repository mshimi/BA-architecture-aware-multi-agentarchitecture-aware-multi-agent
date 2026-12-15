package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.catalog.internal.domain.excursion.content.Highlights;
import com.example.demo.catalog.internal.domain.excursion.content.Itinerary;
import com.example.demo.catalog.internal.domain.excursion.content.LongDescription;
import com.example.demo.catalog.internal.domain.excursion.content.MeetingPoint;
import com.example.demo.catalog.internal.domain.excursion.content.ShortDescription;
import com.example.demo.catalog.internal.domain.excursion.content.Title;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Full read model of an {@link com.example.demo.catalog.internal.domain.excursion.Excursion} — a 1:1 mirror of
 * the aggregate's persisted state, flattened into read-side types. The excursion is a single {@code excursions}
 * row (embedded value objects as columns + JSON documents, no relationships), so this row carries all of it in
 * one object.
 *
 * <p>Its public shape uses only read-side types: cross-module references are plain {@link UUID}s, money is a
 * {@link BigDecimal}, per-language text stays {@link Translated} (every translation, for the admin content
 * editor), and the JSON collections become the nested read records ({@link ItineraryStep}, {@link CustomInfoItem},
 * {@link BookingField}, {@link Cancellation}, {@link ChildrenPolicy}, {@link AreaTransfer}). The <em>second</em> constructor is the
 * VO boundary: it takes the aggregate's persistent value objects and transforms them into those read types, and
 * it is the only place the domain VOs appear — as constructor parameters. {@code ExcursionViewJooqRepository}
 * calls it after deserialising the JSON(B) columns back into those VOs, which is why the transformation lives
 * here rather than being repeated at each call site.
 *
 * <p>Collections are never {@code null}: the mapping helpers default absent input to an empty collection, so
 * consumers can skip null checks.
 */
public record ExcursionRow(
        // ── Identity / classification ──
        UUID id,
        String slug,
        ExcursionType type,
        ExcursionStatus status,
        TransferRequirement transferRequirement,
        /** Whether a booking pays immediately or awaits supplier confirmation; never null (defaults INSTANT). */
        ConfirmationMode confirmationMode,
        Currency costCurrency,

        // ── Ownership / meta ──
        UUID supplierId,
        String supplierExcursionName,
        UUID cityId,
        /**
         * The excursion's time-zone OVERRIDE, or {@code null} when it runs on its city's zone — which is the
         * normal state. Not the effective zone: resolving that needs the city, which lives in another module.
         */
        String zoneId,
        boolean limited,
        Set<Language> guideLanguages,

        // ── Media ──
        UUID coverImageId,
        List<UUID> imageIds,
        List<UUID> videoIds,

        // ── Content ──
        Translated<String> title,
        Translated<String> shortDescription,
        Translated<String> longDescription,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        List<Translated<String>> highlights,
        List<ItineraryStep> itinerary,
        Set<Language> contentLanguages,
        /** Locales editorially approved for indexing beyond implied English (SEO batch 3); never null. */
        Set<Language> approvedLocales,

        // ── Constraints ──
        boolean childrenAllowed,
        Integer minAge,
        int minPax,
        Integer maxPax,
        Integer durationMinutes,

        // ── Classification (excursionref) ──
        Set<UUID> categoryIds,
        Set<UUID> tagIds,
        Set<UUID> infoItemIds,
        /** The excursion's own info lines (inclusions / exclusions / what-to-bring), in authoring order; never null. */
        List<CustomInfoItem> customInfoItems,
        Set<UUID> reviewPointIds,
        List<BookingField> bookingFields,
        /** The booking-field amendment rule; never null on read — an unset row reads as the default. */
        BookingFieldAmendment bookingFieldAmendment,
        /** The excursion's own category order; empty (never null) = follows the reference lists' global order. */
        List<UUID> categoryOrder,
        /** The excursion's own info-block order over shared AND custom ids; empty = default order. */
        List<UUID> infoItemOrder,
        /** The excursion's own review-point order; empty = follows the global order. */
        List<UUID> reviewPointOrder,

        // ── Policies / transfer ──
        Cancellation cancellation,
        List<ChildrenPolicy> childrenPolicies,
        List<AreaTransfer> areaTransfers,

        // ── Publication audit ──
        String rejectionNote,
        String unpublishReason,
        String publishedBy,
        Instant publishedAt,

        // ── Audit ──
        String createdBy,
        CreatorRole createdByRole,
        Instant createdAt,
        Instant updatedAt) {

    /**
     * VO constructor: maps the aggregate's persistent value objects into the read types, then delegates to the
     * canonical constructor. Parameter order matches {@code ExcursionViewJooqRepository.toView}, which is its
     * caller.
     */
    public ExcursionRow(
            UUID id,
            String slug,
            ExcursionType type,
            ExcursionStatus status,
            TransferRequirement transferRequirement,
            ConfirmationMode confirmationMode,
            Currency costCurrency,
            UUID supplierId,
            String supplierExcursionName,
            UUID cityId,
            String zoneId,
            boolean limited,
            Set<Language> guideLanguages,
            UUID coverImageId,
            Set<MediaItem> images,
            Set<MediaItem> videos,
            Title title,
            ShortDescription shortDescription,
            LongDescription longDescription,
            MeetingPoint meetingPoint,
            Highlights highlights,
            Itinerary itinerary,
            Set<Language> contentLanguages,
            Set<Language> approvedLocales,
            boolean childrenAllowed,
            Integer minAge,
            int minPax,
            Integer maxPax,
            Integer durationMinutes,
            Set<UUID> categoryIds,
            Set<UUID> tagIds,
            Set<UUID> infoItemIds,
            List<com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem> customInfoItems,
            Set<UUID> reviewPointIds,
            List<BookingFieldAssignment> bookingFields,
            com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment
                    bookingFieldAmendment,
            List<UUID> categoryOrder,
            List<UUID> infoItemOrder,
            List<UUID> reviewPointOrder,
            CancellationPolicy cancellationPolicy,
            List<com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy> childrenPolicies,
            Set<com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer> areaTransfers,
            String rejectionNote,
            String unpublishReason,
            String publishedBy,
            Instant publishedAt,
            String createdBy,
            CreatorRole createdByRole,
            Instant createdAt,
            Instant updatedAt) {
        this(
                id, slug, type, status, transferRequirement,
                confirmationMode == null ? ConfirmationMode.INSTANT : confirmationMode, costCurrency,
                supplierId, supplierExcursionName, cityId, zoneId, limited, orEmpty(guideLanguages),
                coverImageId, mapMediaIds(images), mapMediaIds(videos),
                title == null ? null : mapStrings(title.text(), v -> v.value()),
                shortDescription == null ? null : mapStrings(shortDescription.text(), v -> v.value()),
                longDescription == null ? null : mapStrings(longDescription.text(), v -> v.value()),
                meetingPoint == null ? null : mapStrings(meetingPoint.description(), v -> v.value()),
                meetingPoint == null || meetingPoint.address() == null ? null : meetingPoint.address().value(),
                mapHighlights(highlights),
                mapItinerary(itinerary),
                orEmpty(contentLanguages),
                orEmpty(approvedLocales),
                childrenAllowed, minAge, minPax, maxPax, durationMinutes,
                orEmpty(categoryIds), orEmpty(tagIds), orEmpty(infoItemIds), mapCustomInfoItems(customInfoItems),
                orEmpty(reviewPointIds),
                mapBookingFields(bookingFields),
                mapAmendment(bookingFieldAmendment),
                orEmptyList(categoryOrder), orEmptyList(infoItemOrder), orEmptyList(reviewPointOrder),
                mapCancellation(cancellationPolicy), mapChildrenPolicies(childrenPolicies), mapAreaTransfers(areaTransfers),
                rejectionNote, unpublishReason, publishedBy, publishedAt,
                createdBy, createdByRole, createdAt, updatedAt);
    }

    // ── Mapping helpers (domain value object → read type; absent collections default to empty) ──────────

    /**
     * The locales ready for search indexing, as sorted lowercase codes with implied {@code en} first (SEO
     * batch 3): English always, every other locale only when BOTH editorially approved and still structurally
     * complete — a content edit that breaks a translation demotes it here without touching the stored approval.
     * Static so the sitemap feed (which never builds a whole row) applies the identical rule.
     */
    public static List<String> readyLocaleCodes(Set<Language> contentLanguages, Set<Language> approvedLocales) {
        Set<Language> complete = contentLanguages == null ? Set.of() : contentLanguages;
        Set<Language> approved = approvedLocales == null ? Set.of() : approvedLocales;
        return java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(Language.ENGLISH),
                        approved.stream().filter(complete::contains))
                .map(Language::code)
                .distinct()
                .sorted(java.util.Comparator.comparing((String code) -> !code.equals("en"))
                        .thenComparing(java.util.Comparator.naturalOrder()))
                .toList();
    }

    /** This row's {@link #readyLocaleCodes(Set, Set)}. */
    public List<String> readyLocaleCodes() {
        return readyLocaleCodes(contentLanguages, approvedLocales);
    }

    private static <T> Set<T> orEmpty(Set<T> values) {
        return values == null ? Set.of() : values;
    }

    /** A JSON list column that is NULL on rows written before it existed reads as empty. */
    private static <T> List<T> orEmptyList(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    /**
     * Visible beyond this record so {@link ContentLogRow} — and the naming projection behind
     * {@link ExcursionTitleRow}, which reads {@code content_title} without the rest of the row — reuse the exact
     * same content mapping.
     */
    public static <V> Translated<String> mapStrings(Translated<V> translated, Function<V, String> extractor) {
        if (translated == null) {
            return null;
        }
        Map<Language, String> mapped = new EnumMap<>(Language.class);
        translated.raw().forEach((lang, value) -> mapped.put(lang, extractor.apply(value)));
        return new Translated<>(mapped);
    }

    private static List<UUID> mapMediaIds(Set<MediaItem> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .sorted(Comparator.comparingInt(MediaItem::priority))
                .map(MediaItem::mediaId)
                .toList();
    }

    static List<Translated<String>> mapHighlights(Highlights highlights) {
        if (highlights == null) {
            return List.of();
        }
        return highlights.items().stream()
                .map(item -> mapStrings(item.text(), v -> v.value()))
                .toList();
    }

    static List<ItineraryStep> mapItinerary(Itinerary itinerary) {
        if (itinerary == null) {
            return List.of();
        }
        return itinerary.steps().stream()
                .map(step -> new ItineraryStep(
                        mapStrings(step.title(), v -> v.value()),
                        mapStrings(step.description(), v -> v.value())))
                .toList();
    }

    private static List<CustomInfoItem> mapCustomInfoItems(
            List<com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .map(item -> new CustomInfoItem(item.id(), item.kind(), item.text()))
                .toList();
    }

    private static List<BookingField> mapBookingFields(List<BookingFieldAssignment> fields) {
        if (fields == null) {
            return List.of();
        }
        return fields.stream()
                .map(f -> new BookingField(f.bookingFieldId(), f.required(), f.scope().name(), f.sortOrder()))
                .toList();
    }

    /**
     * The amendment rule as a read type. A row written before the rule existed carries none, and reads as the
     * platform default (allowed, 24 hours) — the same substitution the aggregate makes, so both sides agree.
     */
    private static BookingFieldAmendment mapAmendment(
            com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment amendment) {
        if (amendment == null) {
            return new BookingFieldAmendment(AmendmentPolicy.ALLOWED,
                    com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment
                            .DEFAULT_HOURS_BEFORE_START);
        }
        return new BookingFieldAmendment(AmendmentPolicy.valueOf(amendment.policy().name()),
                amendment.hoursBeforeStart());
    }

    private static Cancellation mapCancellation(CancellationPolicy policy) {
        if (policy == null) {
            return null;
        }
        List<Cancellation.Tier> tiers = policy.tiers() == null ? List.of()
                : policy.tiers().stream()
                        .map(t -> new Cancellation.Tier(t.hoursBeforeDeparture(), t.refundPercent()))
                        .toList();
        return new Cancellation(policy.name(), policy.notes(), tiers);
    }

    private static List<ChildrenPolicy> mapChildrenPolicies(
            List<com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy> policies) {
        if (policies == null) {
            return List.of();
        }
        return policies.stream()
                .map(p -> new ChildrenPolicy(p.id(), p.name(), p.usage(),
                        p.bands().stream()
                                .map(b -> new ChildrenPolicy.AgeBand(b.label(), b.ageFrom(), b.ageTo(), b.percentage()))
                                .toList()))
                .toList();
    }

    private static List<AreaTransfer> mapAreaTransfers(
            Set<com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer> rules) {
        if (rules == null) {
            return List.of();
        }
        return rules.stream()
                .map(r -> new AreaTransfer(r.id(), r.areaId(), r.cost().amount(),
                        r.pickupWindow().earliestMinutes(), r.pickupWindow().latestMinutes()))
                .toList();
    }

    // ── Nested read records ───────────────────────────────────────────────────────────────────────────

    /** One itinerary step — a per-language title + description. */
    public record ItineraryStep(Translated<String> title, Translated<String> description) {
    }

    /** One of the excursion's own info lines: its stable id, section {@code kind} and per-language text. */
    public record CustomInfoItem(UUID id, InfoKind kind, Translated<String> text) {
    }

    /** One booking-field assignment ({@code scope} is the excursionref scope name). */
    public record BookingField(UUID bookingFieldId, boolean required, String scope, int sortOrder) {
    }

    /** Whether guests may amend their booking-field answers, and the cut-off in hours before the start. */
    public record BookingFieldAmendment(AmendmentPolicy policy, int hoursBeforeStart) {
    }

    /** Whether guests may change their booking-field answers after booking. */
    public enum AmendmentPolicy {
        ALLOWED,
        DENIED
    }

    /** Cancellation policy with its refund tiers. */
    public record Cancellation(String name, String notes, List<Tier> tiers) {

        /** One refund tier. */
        public record Tier(int hoursBeforeDeparture, int refundPercent) {
        }
    }

    /** One children-pricing policy with its age bands. */
    public record ChildrenPolicy(UUID id, String name, ChildrenPolicyUsage usage, List<AgeBand> bands) {

        /** One age band of a children policy. */
        public record AgeBand(String label, int ageFrom, int ageTo, int percentage) {
        }
    }

    /** One per-area transfer rule ({@code amount} in the excursion's cost currency). */
    public record AreaTransfer(UUID id, UUID areaId, BigDecimal amount, int earliestMinutes, int latestMinutes) {
    }
}
