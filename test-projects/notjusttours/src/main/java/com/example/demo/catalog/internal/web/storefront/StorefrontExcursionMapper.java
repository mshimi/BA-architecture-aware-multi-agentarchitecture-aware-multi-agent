package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.external.MarkupGateway;
import com.example.demo.catalog.internal.external.SupplierGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.queries.views.LiveExcursionRow;
import com.example.demo.catalog.internal.queries.views.RefOrdering;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Assembles the <strong>storefront</strong> live-excursion views ({@link StorefrontLiveExcursionView}) from a
 * catalog {@link LiveExcursionDetail}. The public counterpart to the admin {@code ExcursionViewMapper}, kept fully
 * separate so the storefront's shape and enrichment evolve independently of the admin portal.
 *
 * <p>It enriches the row's raw cross-module ids through the catalog's anti-corruption gateways (supplier /
 * excursionref / geography / markup / currency): the list path resolves every supplier + city + markup on the page
 * in one batch (no N+1); the detail path does single lookups. Every shape is <strong>public-safe</strong> — a light
 * supplier block and no audit. References that no longer resolve are kept id-only rather than dropped.
 */
@Component
class StorefrontExcursionMapper {

    private final SupplierGateway suppliers;
    private final ExcursionRefGateway refs;
    private final GeographyGateway geo;
    private final CurrencyGateway currency;
    private final MarkupGateway markup;

    StorefrontExcursionMapper(SupplierGateway suppliers, ExcursionRefGateway refs, GeographyGateway geo,
            CurrencyGateway currency, MarkupGateway markup) {
        this.suppliers = suppliers;
        this.refs = refs;
        this.geo = geo;
        this.currency = currency;
        this.markup = markup;
    }

    // ── Public shapes ────────────────────────────────────────────────────────────────────────────────

    /**
     * A page of storefront cards — each the summary excursion fields plus a few marketing extras
     * ({@code shortDescription}, {@code categories}, {@code cancellation}) and the live block, so a card can entice
     * a click without a full detail fetch. Supplier + city resolved once over the whole page. Every price is
     * converted to {@code targetCurrency} (the visitor's display currency). Each card is flagged {@code liked} when
     * its slug is in {@code likedSlugs} (the signed-in visitor's favourites; empty for anonymous visitors).
     */
    Page<StorefrontLiveExcursionView> liveCards(org.springframework.data.domain.Page<LiveExcursionDetail> details,
            Currency targetCurrency, Set<String> likedSlugs) {
        org.springframework.data.domain.Page<ExcursionRow> rows = details.map(LiveExcursionDetail::excursion);
        Map<UUID, SupplierGateway.SupplierSummaryInfo> supplierById = batchSuppliers(rows);
        Map<UUID, GeographyGateway.CityInfo> cityById = batchCities(rows);
        Map<UUID, BigDecimal> markupById = batchMarkups(rows);
        List<StorefrontLiveExcursionView> content = details.getContent().stream()
                .map(d -> {
                    ExcursionRow row = d.excursion();
                    StorefrontExcursionView excursion = summaryBase(row)
                            .supplier(supplierRef(row.supplierId(), supplierById.get(row.supplierId())))
                            .city(cityFrom(row.cityId(), cityById))
                            .shortDescription(row.shortDescription())
                            .categories(categories(row.categoryIds(), row.categoryOrder()))
                            .cancellation(row.cancellation())
                            .build();
                    // Retail = NET marked up (in the cost currency), then converted to the display currency.
                    return StorefrontLiveExcursionView.builder().excursion(excursion).live(live(d.live()))
                            .liked(likedSlugs.contains(row.slug()))
                            .build()
                            .markUp(markupById.get(row.id()))
                            .convertTo(targetCurrency, currency);
                })
                .toList();
        return new Page<>(content, details.getNumber(), details.getSize(), details.getTotalElements());
    }

    /**
     * The full storefront detail of a live excursion — all marketing content, a light supplier block, no audit,
     * with every price converted to {@code targetCurrency} (the visitor's display currency). Flagged {@code liked}
     * when its slug is in {@code likedSlugs} (the signed-in visitor's favourites; empty for anonymous visitors).
     */
    StorefrontLiveExcursionView liveDetail(LiveExcursionDetail detail, Currency targetCurrency, Set<String> likedSlugs) {
        ExcursionRow row = detail.excursion();
        SupplierGateway.SupplierSummaryInfo supplier = row.supplierId() == null ? null
                : suppliers.supplierSummary(row.supplierId()).orElse(null);
        StorefrontExcursionView excursion = detailBase(row)
                .supplier(supplierRef(row.supplierId(), supplier))
                .build();
        BigDecimal markupPercent = markup.excursionMarkupPercent(row.id(), row.supplierId());
        return StorefrontLiveExcursionView.builder().excursion(excursion).live(live(detail.live()))
                .liked(likedSlugs.contains(row.slug()))
                .build()
                .markUp(markupPercent)
                .convertTo(targetCurrency, currency);
    }

    // ── Excursion field shapes ───────────────────────────────────────────────────────────────────────

    /** The card fields (identity + cover + a few list-level fields); the caller adds supplier / city / extras. */
    private StorefrontExcursionView.StorefrontExcursionViewBuilder summaryBase(ExcursionRow row) {
        return StorefrontExcursionView.builder()
                .id(row.id())
                .slug(row.slug())
                .title(row.title())
                .type(row.type())
                .status(row.status())
                .transferRequirement(row.transferRequirement())
                .costCurrency(row.costCurrency())
                .limited(row.limited())
                .contentLanguages(row.contentLanguages())
                .childrenAllowed(row.childrenAllowed())
                .minPax(row.minPax())
                .maxPax(row.maxPax())
                .durationMinutes(row.durationMinutes())
                .coverImageId(row.coverImageId())
                .createdAt(row.createdAt());
    }

    /** Every detail field (all content, constraints, resolved references, policies) except the supplier block. */
    private StorefrontExcursionView.StorefrontExcursionViewBuilder detailBase(ExcursionRow row) {
        return StorefrontExcursionView.builder()
                .id(row.id())
                .slug(row.slug())
                .title(row.title())
                .type(row.type())
                .status(row.status())
                .transferRequirement(row.transferRequirement())
                .costCurrency(row.costCurrency())
                .city(city(row.cityId()))
                .limited(row.limited())
                .guideLanguages(row.guideLanguages())
                .coverImageId(row.coverImageId())
                .imageIds(row.imageIds())
                .videoIds(row.videoIds())
                .shortDescription(row.shortDescription())
                .longDescription(row.longDescription())
                .meetingPointDescription(row.meetingPointDescription())
                .meetingPointAddress(row.meetingPointAddress())
                .highlights(row.highlights())
                .itinerary(row.itinerary())
                .contentLanguages(row.contentLanguages())
                .readyLocales(row.readyLocaleCodes())
                .childrenAllowed(row.childrenAllowed())
                .minAge(row.minAge())
                .minPax(row.minPax())
                .maxPax(row.maxPax())
                .durationMinutes(row.durationMinutes())
                .categories(categories(row.categoryIds(), row.categoryOrder()))
                .tags(tags(row.tagIds()))
                .infoItems(infoItems(row.infoItemIds(), row.customInfoItems(), row.infoItemOrder()))
                .reviewPoints(reviewPoints(row.reviewPointIds(), row.reviewPointOrder()))
                .bookingFields(bookingFields(row.bookingFields()))
                .cancellation(row.cancellation())
                .childrenPolicies(row.childrenPolicies())
                .areaTransfers(areaTransfers(row.areaTransfers()));
    }

    /** The live-projection block from a {@link LiveExcursionRow} (the displayed social-proof figures + prices). */
    private static StorefrontLiveExcursionView.Live live(LiveExcursionRow r) {
        return StorefrontLiveExcursionView.Live.builder()
                .state(r.state())
                .currency(r.fromPriceCurrency())
                .fromPrice(r.fromPriceAmount())
                .fromPriceAfterOffer(r.fromPriceOfferAmount())
                .offerKind(r.fromPriceOfferKind())
                .bookingCount(r.displayBookingCount())
                .reviewCount(r.displayReviewCount())
                .averageRating(r.displayAverageRating())
                .onRequest(r.confirmationMode().needsSupplierConfirmation())
                .hasUpcomingDeparture(r.hasUpcomingDeparture())
                .liveAt(r.liveAt())
                .removedAt(r.removedAt())
                .build();
    }

    // ── Supplier resolution (light block only) ───────────────────────────────────────────────────────

    private Map<UUID, SupplierGateway.SupplierSummaryInfo> batchSuppliers(
            org.springframework.data.domain.Page<ExcursionRow> rows) {
        Set<UUID> ids = rows.getContent().stream()
                .map(ExcursionRow::supplierId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return suppliers.summariesByIds(ids).stream()
                .collect(Collectors.toMap(SupplierGateway.SupplierSummaryInfo::id, Function.identity()));
    }

    /** Resolve the platform markup % for every excursion on the page in one batch (excursion id → percentage). */
    private Map<UUID, BigDecimal> batchMarkups(org.springframework.data.domain.Page<ExcursionRow> rows) {
        List<MarkupGateway.MarkupTarget> targets = rows.getContent().stream()
                .map(r -> new MarkupGateway.MarkupTarget(r.id(), r.supplierId()))
                .toList();
        return markup.excursionMarkupPercents(targets);
    }

    private static StorefrontExcursionView.Supplier supplierRef(UUID id, SupplierGateway.SupplierSummaryInfo s) {
        if (s == null) {
            return id == null ? null : StorefrontExcursionView.Supplier.builder().id(id).build();
        }
        return StorefrontExcursionView.Supplier.builder()
                .id(s.id())
                .companyName(s.companyName())
                .country(s.country())
                .logoImageId(s.logoImageId())
                .build();
    }

    // ── Geography resolution (city + transfer areas) ─────────────────────────────────────────────────

    private Map<UUID, GeographyGateway.CityInfo> batchCities(org.springframework.data.domain.Page<ExcursionRow> rows) {
        Set<UUID> ids = rows.getContent().stream()
                .map(ExcursionRow::cityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return geo.cities().stream()
                .filter(c -> ids.contains(c.id()))
                .collect(Collectors.toMap(GeographyGateway.CityInfo::id, Function.identity()));
    }

    private StorefrontExcursionView.City cityFrom(UUID cityId, Map<UUID, GeographyGateway.CityInfo> byId) {
        if (cityId == null) {
            return null;
        }
        GeographyGateway.CityInfo c = byId.get(cityId);
        return c == null ? new StorefrontExcursionView.City(cityId, null, null, null) : toCity(c);
    }

    private StorefrontExcursionView.City city(UUID cityId) {
        if (cityId == null) {
            return null;
        }
        return geo.citySummary(cityId)
                .map(StorefrontExcursionMapper::toCity)
                .orElseGet(() -> new StorefrontExcursionView.City(cityId, null, null, null));
    }

    private static StorefrontExcursionView.City toCity(GeographyGateway.CityInfo c) {
        return new StorefrontExcursionView.City(c.id(), c.countryId(), c.slug(), c.name());
    }

    private List<StorefrontExcursionView.AreaTransfer> areaTransfers(List<ExcursionRow.AreaTransfer> transfers) {
        if (transfers == null || transfers.isEmpty()) {
            return List.of();
        }
        return transfers.stream()
                .map(t -> new StorefrontExcursionView.AreaTransfer(
                        t.id(), area(t.areaId()), t.amount(), t.earliestMinutes(), t.latestMinutes()))
                .toList();
    }

    private StorefrontExcursionView.Area area(UUID areaId) {
        if (areaId == null) {
            return null;
        }
        return geo.areaSummary(areaId)
                .map(a -> new StorefrontExcursionView.Area(a.id(), city(a.cityId()), a.slug(), a.name()))
                .orElseGet(() -> new StorefrontExcursionView.Area(areaId, null, null, null));
    }

    // ── excursionref resolution (small reference tables — resolved once per call) ─────────────────────
    // Order is never the id set's iteration order (a hash set): each list is arranged by RefOrdering — the
    // excursion's own arrangement first, then the reference lists' global order (see RefOrdering).

    private List<StorefrontExcursionView.NamedRef> categories(Set<UUID> ids, List<UUID> order) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.CategoryInfo> byId = refs.categories().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.CategoryInfo::id, Function.identity()));
        List<StorefrontExcursionView.NamedRef> resolved = ids.stream()
                .map(id -> {
                    ExcursionRefGateway.CategoryInfo c = byId.get(id);
                    return c == null ? new StorefrontExcursionView.NamedRef(id, null, null)
                            : new StorefrontExcursionView.NamedRef(c.id(), c.slug(), c.name());
                })
                .toList();
        return RefOrdering.arrange(resolved, StorefrontExcursionView.NamedRef::id, order,
                RefOrdering.globalOrder(StorefrontExcursionView.NamedRef::id,
                        ref -> byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null,
                        StorefrontExcursionView.NamedRef::slug));
    }

    private List<StorefrontExcursionView.NamedRef> tags(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.TagInfo> byId = refs.tags().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.TagInfo::id, Function.identity()));
        return ids.stream()
                .map(id -> {
                    ExcursionRefGateway.TagInfo t = byId.get(id);
                    return t == null ? new StorefrontExcursionView.NamedRef(id, null, null)
                            : new StorefrontExcursionView.NamedRef(t.id(), t.slug(), t.name());
                })
                .toList();
    }

    /**
     * The info block: the shared references resolved to kind + text (id-only when one no longer resolves) and the
     * excursion's own custom lines — one list, since the guest need not know which is which. Ordered by the
     * excursion's own arrangement, else by kind → shared (global rank) → custom (authoring order).
     */
    private List<StorefrontExcursionView.InfoItemRef> infoItems(Set<UUID> ids, List<ExcursionRow.CustomInfoItem> custom,
            List<UUID> order) {
        Map<UUID, ExcursionRefGateway.InfoItemInfo> byId = ids == null || ids.isEmpty() ? Map.of()
                : refs.infoItems().stream()
                        .collect(Collectors.toMap(ExcursionRefGateway.InfoItemInfo::id, Function.identity()));
        Map<UUID, Integer> authoringIndex = new java.util.HashMap<>();
        List<StorefrontExcursionView.InfoItemRef> merged = new java.util.ArrayList<>();
        if (ids != null) {
            for (UUID id : ids) {
                ExcursionRefGateway.InfoItemInfo i = byId.get(id);
                merged.add(i == null ? new StorefrontExcursionView.InfoItemRef(id, null, null)
                        : new StorefrontExcursionView.InfoItemRef(i.id(), i.kind(), i.text()));
            }
        }
        if (custom != null) {
            for (ExcursionRow.CustomInfoItem c : custom) {
                authoringIndex.put(c.id(), authoringIndex.size());
                merged.add(new StorefrontExcursionView.InfoItemRef(c.id(), c.kind(), c.text()));
            }
        }
        return RefOrdering.arrange(merged, StorefrontExcursionView.InfoItemRef::id, order,
                RefOrdering.infoOrder(StorefrontExcursionView.InfoItemRef::id,
                        ref -> ref.kind() == null ? null : ref.kind().ordinal(),
                        ref -> authoringIndex.containsKey(ref.id()),
                        ref -> authoringIndex.containsKey(ref.id()) ? authoringIndex.get(ref.id())
                                : byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null));
    }

    private List<StorefrontExcursionView.NamedRef> reviewPoints(Set<UUID> ids, List<UUID> order) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.ReviewPointInfo> byId = refs.reviewPoints().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.ReviewPointInfo::id, Function.identity()));
        List<StorefrontExcursionView.NamedRef> resolved = ids.stream()
                .map(id -> {
                    ExcursionRefGateway.ReviewPointInfo rp = byId.get(id);
                    return rp == null ? new StorefrontExcursionView.NamedRef(id, null, null)
                            : new StorefrontExcursionView.NamedRef(rp.id(), rp.slug(), rp.label());
                })
                .toList();
        return RefOrdering.arrange(resolved, StorefrontExcursionView.NamedRef::id, order,
                RefOrdering.globalOrder(StorefrontExcursionView.NamedRef::id,
                        ref -> byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null,
                        StorefrontExcursionView.NamedRef::slug));
    }

    private List<StorefrontExcursionView.BookingFieldRef> bookingFields(List<ExcursionRow.BookingField> assignments) {
        if (assignments == null || assignments.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.BookingFieldInfo> byId = refs.bookingFields().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.BookingFieldInfo::id, Function.identity()));
        return assignments.stream()
                .map(a -> {
                    ExcursionRefGateway.BookingFieldInfo f = byId.get(a.bookingFieldId());
                    return new StorefrontExcursionView.BookingFieldRef(
                            a.bookingFieldId(),
                            f == null ? null : f.code(),
                            f == null ? null : f.type(),
                            f == null ? null : f.label(),
                            a.required(), a.scope(), a.sortOrder());
                })
                .toList();
    }

}
