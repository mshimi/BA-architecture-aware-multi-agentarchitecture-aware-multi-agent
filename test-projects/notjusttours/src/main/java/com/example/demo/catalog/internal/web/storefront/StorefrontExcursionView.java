package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.Builder;

/**
 * The <strong>storefront</strong> presentation view of an excursion — the public counterpart to the admin
 * {@code ExcursionView}. Deliberately its <em>own</em> type (its own fields, its own nested records) so the public
 * API and the admin portal evolve independently: a field added to the admin view never appears here unless the
 * {@link StorefrontExcursionMapper} maps it, and a storefront change never touches the admin view.
 *
 * <p>Public-safe by construction: the {@link Supplier} block is <strong>light</strong> (name / country / logo —
 * never the reservation email / phone / internal status), and there is <strong>no audit block</strong> (no
 * creator / publisher / reasons). One type, two shapes filled by the mapper — a card (identity + cover + a few
 * marketing fields) and a full detail — with {@code @JsonInclude(NON_NULL)} omitting whatever a shape leaves unset.
 * Content sub-records reuse the catalog read-side {@link ExcursionRow} types.
 */
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StorefrontExcursionView(
        // ── Identity / classification ──
        UUID id,
        String slug,
        Translated<String> title,
        ExcursionType type,
        ExcursionStatus status,
        TransferRequirement transferRequirement,
        // Internal only — the supplier's pricing currency, needed to order markUp() before convertTo().
        // Never serialized: the client-facing currency label is the live block's / calendar's (display)
        // currency, and this one no longer matches the amounts once convertTo has run.
        @JsonIgnore Currency costCurrency,

        // ── Ownership / meta (light supplier only) ──
        Supplier supplier,
        City city,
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
        /**
         * Locale codes ready for search indexing (SEO batch 3): English plus every approved locale whose
         * translation is still structurally complete — lowercase codes ({@code en}, {@code de}), sorted,
         * {@code en} first. Drives the frontend's hreflang set, fallback rendering and indexability.
         */
        List<String> readyLocales,

        // ── Constraints ──
        Boolean childrenAllowed,
        Integer minAge,
        Integer minPax,
        Integer maxPax,
        Integer durationMinutes,

        // ── Classification (excursionref) resolved to names ──
        List<NamedRef> categories,
        List<NamedRef> tags,
        List<InfoItemRef> infoItems,
        List<NamedRef> reviewPoints,
        List<BookingFieldRef> bookingFields,

        // ── Policies / transfer ──
        ExcursionRow.Cancellation cancellation,
        List<ExcursionRow.ChildrenPolicy> childrenPolicies,
        List<AreaTransfer> areaTransfers,

        // ── Listing meta (card only) ──
        Instant createdAt) {

    /**
     * This excursion view with every price converted to {@code target} using {@code converter}. The only prices it
     * carries are the {@link AreaTransfer#amount() area-transfer surcharges} (in {@link #costCurrency}); the rest of
     * the view is unchanged. Returns {@code this} when there is nothing to convert.
     */
    public StorefrontExcursionView convertTo(Currency target, CurrencyGateway converter) {
        if (target == null || costCurrency == null || areaTransfers == null || areaTransfers.isEmpty()) {
            return this;
        }
        List<AreaTransfer> converted = areaTransfers.stream()
                .map(transfer -> transfer.convertTo(costCurrency, target, converter))
                .toList();
        return toBuilder().areaTransfers(converted).build();
    }

    /**
     * This excursion view with the platform markup {@code percentage} applied to its NET prices (the area-transfer
     * surcharges), in {@link #costCurrency}. Call <strong>before</strong> {@link #convertTo}. Returns {@code this}
     * when there is nothing to mark up.
     */
    public StorefrontExcursionView markUp(BigDecimal percentage) {
        if (percentage == null || costCurrency == null || areaTransfers == null || areaTransfers.isEmpty()) {
            return this;
        }
        List<AreaTransfer> marked = areaTransfers.stream()
                .map(transfer -> transfer.markUp(percentage, costCurrency))
                .toList();
        return toBuilder().areaTransfers(marked).build();
    }

    /** The light, public-safe supplier block: name / country / logo. Id-only when the supplier can't be resolved. */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Supplier(UUID id, String companyName, String country, UUID logoImageId) {
    }

    /** A resolved reference to a named catalog dimension; {@code slug}/{@code name} null when it no longer resolves. */
    public record NamedRef(UUID id, String slug, Translated<String> name) {
    }

    /**
     * One line of the info block with its section {@code kind} (INCLUSION / EXCLUSION / WHAT_TO_BRING / NOTICE),
     * so the storefront can render "what's included", "not included", "what to bring" and "good to know" as
     * separate blocks instead of one undifferentiated checklist. Shared references and the excursion's own custom
     * lines arrive merged in one list, indistinguishable on purpose — the guest does not care where a line came
     * from. {@code kind}/{@code name} null only for a shared reference that no longer resolves.
     */
    public record InfoItemRef(UUID id, InfoKind kind, Translated<String> name) {
    }

    /** The owning city, resolved from geography; {@code countryId}/{@code slug}/{@code name} null if unresolved. */
    public record City(UUID id, UUID countryId, String slug, Translated<String> name) {
    }

    /** The transfer's area, resolved from geography, with its parent {@link City}; fields null if unresolved. */
    public record Area(UUID id, City city, String slug, String name) {
    }

    /** One per-area transfer rule with its area resolved ({@code amount} in the excursion's cost currency). */
    public record AreaTransfer(UUID id, Area area, BigDecimal amount, int earliestMinutes, int latestMinutes) {

        /** This transfer with its {@code amount} converted from {@code from} to {@code target}. */
        public AreaTransfer convertTo(Currency from, Currency target, CurrencyGateway converter) {
            return new AreaTransfer(id, area, converter.convert(amount, from, target), earliestMinutes, latestMinutes);
        }

        /** This transfer with the markup {@code percentage} applied to its NET {@code amount} (in {@code currency}). */
        public AreaTransfer markUp(BigDecimal percentage, Currency currency) {
            return new AreaTransfer(id, area, StorefrontMarkup.apply(amount, percentage, currency),
                    earliestMinutes, latestMinutes);
        }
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
