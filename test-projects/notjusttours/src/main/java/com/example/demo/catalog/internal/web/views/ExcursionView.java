package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.Builder;

/**
 * The single presentation view of an excursion for every portal — the {@link ExcursionViewMapper} builds each
 * <em>shape</em> (summary vs detail, admin vs supplier vs storefront) from this one type instead of a DTO per
 * portal. A shape fills only the fields it exposes and leaves the rest {@code null}; {@code @JsonInclude(NON_NULL)}
 * then omits the unset fields, so a summary serializes just its handful of fields while a detail serializes all.
 *
 * <p>The differences between shapes are only about <em>which</em> fields are populated:
 * <ul>
 *   <li>summary vs detail — the summary fills identity + title + supplier + cover; the detail adds all content,
 *       constraints, resolved references, policies and audit;</li>
 *   <li>admin vs supplier — the {@link Supplier} block is filled for admin/storefront and left {@code null} for
 *       the supplier portal (a supplier does not need its own details repeated on every card).</li>
 * </ul>
 *
 * <p>Numeric/boolean fields are boxed so a summary can omit them. Content sub-records reuse {@link ExcursionRow}'s
 * read-side types ({@link ExcursionRow.ItineraryStep}, {@link ExcursionRow.Cancellation}, …).
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExcursionView(
        // ── Identity / classification ──
        UUID id,
        String slug,
        Translated<String> title,
        ExcursionType type,
        ExcursionStatus status,
        TransferRequirement transferRequirement,
        /** Whether a booking pays immediately (INSTANT) or awaits supplier confirmation (ON_REQUEST). */
        ConfirmationMode confirmationMode,
        Currency costCurrency,

        // ── Ownership / meta (supplier block null for the supplier portal) ──
        Supplier supplier,
        String supplierExcursionName,
        City city,
        /**
         * The excursion's time-zone OVERRIDE, or {@code null} when it runs on its {@link #city()}'s zone — which
         * is the normal state, and what the admin UI should present as "inherits".
         *
         * <p>Deliberately the override rather than the resolved effective zone: showing an editor the value it can
         * actually change keeps "clear this" meaningful. The city's own zone is read from the geography module.
         */
        String zoneId,
        Boolean limited,
        Set<Language> guideLanguages,

        // ── Media ──
        UUID coverImageId,
        List<UUID> imageIds,
        List<UUID> videoIds,

        // ── Content (every translation) ──
        Translated<String> shortDescription,
        Translated<String> longDescription,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        List<Translated<String>> highlights,
        List<ExcursionRow.ItineraryStep> itinerary,
        Set<Language> contentLanguages,
        /** Locales approved for search indexing beyond implied English (SEO batch 3). */
        Set<Language> approvedLocales,

        // ── Constraints ──
        Boolean childrenAllowed,
        Integer minAge,
        Integer minPax,
        Integer maxPax,
        Integer durationMinutes,

        // ── Classification (excursionref) resolved to names ──
        List<NamedRef> categories,
        List<NamedRef> tags,
        /**
         * The whole info block in one list — the shared {@code excursionref} references and the excursion's own
         * custom lines, each tagged with its section {@code kind} and whether it is {@code custom} — in EFFECTIVE
         * display order (the excursion's own arrangement if it has one, else kind → shared by global rank → custom
         * by authoring order), so an editor buckets by kind, keeps the order within a bucket, and knows which lines
         * it may edit in place.
         */
        List<InfoItemRef> infoItems,
        /** Assigned review points in effective display order (own arrangement, else the global order). */
        List<NamedRef> reviewPoints,
        List<BookingFieldRef> bookingFields,
        /**
         * Which of the three orderable collections carry an arrangement of this excursion's own (vs following the
         * reference lists' global order) — what lets the editor offer "reset to default". Detail only.
         */
        CustomOrder customOrder,
        /** The amendment rule in force for <em>new</em> bookings; a booking keeps the one frozen in its snapshot. */
        ExcursionRow.BookingFieldAmendment bookingFieldAmendment,

        // ── Policies / transfer ──
        ExcursionRow.Cancellation cancellation,
        List<ExcursionRow.ChildrenPolicy> childrenPolicies,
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
     * The resolved supplier block — one type for both shapes: a summary fills the light fields (name/country/logo)
     * and a detail fills them all; {@code @JsonInclude(NON_NULL)} omits the rest. Enriched fields are {@code null}
     * when the supplier can't be resolved (the id is still carried).
     */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Supplier(
            UUID id,
            String slug,
            String companyName,
            String country,
            UUID logoImageId,
            String reservationEmail,
            String phone,
            String status,
            Boolean validated) {
    }

    /** A resolved reference to a named catalog dimension; {@code slug}/{@code name} null when it no longer resolves. */
    public record NamedRef(UUID id, String slug, Translated<String> name) {
    }

    /** Per collection: {@code true} when the excursion has arranged it itself (a {@code PUT …/order}), else global. */
    public record CustomOrder(boolean categories, boolean infoItems, boolean reviewPoints) {
    }

    /**
     * One line of the info block. A shared reference resolves {@code kind}/{@code name} from {@code excursionref}
     * (both null when it no longer resolves) and is not {@code custom}; a custom line is the excursion's own,
     * {@code custom} is true, and {@code id} is the id the custom-info-item endpoints address it by.
     */
    public record InfoItemRef(UUID id, InfoKind kind, Translated<String> name, boolean custom) {
    }

    /**
     * The owning city, resolved from the geography module; {@code countryId}/{@code slug}/{@code name}/
     * {@code zoneId} null if unresolved.
     *
     * <p>{@code zoneId} is the city's own time zone — carried so an editor can show what an excursion with no
     * override actually inherits ("follows Hurghada · Africa/Cairo") rather than the unhelpful "follows its city".
     */
    public record City(UUID id, UUID countryId, String slug, Translated<String> name, String zoneId) {
    }

    /**
     * The transfer's area, resolved from the geography module — its parent {@code city} resolved to the same
     * {@link City} summary used elsewhere (id-only when the city no longer resolves, {@code null} when the area
     * carries no city). {@code slug}/{@code name}/{@code city} are {@code null} if the area itself no longer resolves.
     */
    public record Area(UUID id, City city, String slug, String name) {
    }

    /** One per-area transfer rule with its area resolved to a summary ({@code amount} in the excursion's cost currency). */
    public record AreaTransfer(UUID id, Area area, BigDecimal amount, int earliestMinutes, int latestMinutes) {
    }

    /** A booking-field assignment merged with its resolved field ({@code code}/{@code type}/{@code label} null if unresolved). */
    public record BookingFieldRef(
            UUID id,
            String code,
            ExcursionRefGateway.FieldType type,
            Translated<String> label,
            boolean required,
            String scope,
            int sortOrder) {
    }
}
