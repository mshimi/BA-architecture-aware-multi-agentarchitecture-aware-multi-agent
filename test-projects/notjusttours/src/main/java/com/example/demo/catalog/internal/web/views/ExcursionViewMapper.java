package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.external.SupplierGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.queries.views.LiveExcursionRow;
import com.example.demo.catalog.internal.queries.views.RefOrdering;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Assembles the {@link ExcursionView} shapes from a catalog {@link ExcursionRow}, enriching its raw cross-module
 * ids through the catalog's anti-corruption gateways — the supplier's details ({@link SupplierGateway}), the
 * excursionref names ({@link ExcursionRefGateway}) and the geography names ({@link GeographyGateway}). One type,
 * many shapes: the {@code summaryFor…} / {@code detailsFor…} factories fill the slice each portal exposes, so there
 * is no DTO per portal. Enrichment lives in the web layer, not in {@code internal/queries}, so the catalog read side
 * stays catalog-only (splittable into its own service later); the gateways are the seam.
 *
 * <p>The list factories resolve every supplier on the page in <strong>one</strong> batch call (no N+1); the
 * detail factories do a single supplier lookup and resolve the small excursionref reference tables once.
 * References that no longer resolve are kept as id-only (name/slug {@code null}) rather than dropped. The supplier
 * portal shapes leave the {@link ExcursionView.Supplier} block {@code null}.
 */
@Component
public class ExcursionViewMapper {

    private final SupplierGateway suppliers;
    private final ExcursionRefGateway refs;
    private final GeographyGateway geo;

    ExcursionViewMapper(SupplierGateway suppliers, ExcursionRefGateway refs, GeographyGateway geo) {
        this.suppliers = suppliers;
        this.refs = refs;
        this.geo = geo;
    }

    // ── Summary shapes ──────────────────────────────────────────────────────────────────────────────

    /** A page of admin summaries — supplier and city resolved (batched over the whole page). */
    public Page<ExcursionView> summariesForAdmin(org.springframework.data.domain.Page<ExcursionRow> rows) {
        Map<UUID, SupplierGateway.SupplierSummaryInfo> supplierById = batchSuppliers(rows);
        Map<UUID, GeographyGateway.CityInfo> cityById = batchCities(rows);
        return page(rows, row -> summaryBase(row)
                .supplier(supplierRef(row.supplierId(), supplierById.get(row.supplierId())))
                .city(cityFrom(row.cityId(), cityById))
                .build());
    }

    /** A page of supplier-portal summaries — no supplier block (the caller is the supplier); city resolved. */
    public Page<ExcursionView> summariesForSupplier(org.springframework.data.domain.Page<ExcursionRow> rows) {
        Map<UUID, GeographyGateway.CityInfo> cityById = batchCities(rows);
        return page(rows, row -> summaryBase(row).city(cityFrom(row.cityId(), cityById)).build());
    }

    /** A single admin summary (single supplier / city lookup — use {@link #summariesForAdmin} for pages). */
    public ExcursionView summaryForAdmin(ExcursionRow row) {
        SupplierGateway.SupplierSummaryInfo supplier = row.supplierId() == null ? null
                : suppliers.supplierSummary(row.supplierId()).orElse(null);
        return summaryBase(row)
                .supplier(supplierRef(row.supplierId(), supplier))
                .city(city(row.cityId()))
                .build();
    }

    /** A single supplier-portal summary — no supplier block; city resolved. */
    public ExcursionView summaryForSupplier(ExcursionRow row) {
        return summaryBase(row).city(city(row.cityId())).build();
    }

    /** The fields every summary shape carries (no supplier / city block — the shape adds those). */
    private ExcursionView.ExcursionViewBuilder summaryBase(ExcursionRow row) {
        return ExcursionView.builder()
                .id(row.id())
                .slug(row.slug())
                .title(row.title())
                .type(row.type())
                .status(row.status())
                .transferRequirement(row.transferRequirement())
                .confirmationMode(row.confirmationMode())
                .costCurrency(row.costCurrency())
                .zoneId(row.zoneId())
                .limited(row.limited())
                .contentLanguages(row.contentLanguages())
                .approvedLocales(row.approvedLocales())
                .childrenAllowed(row.childrenAllowed())
                .minPax(row.minPax())
                .maxPax(row.maxPax())
                .durationMinutes(row.durationMinutes())
                .coverImageId(row.coverImageId())
                .createdAt(row.createdAt());
    }

    // ── Detail shapes ───────────────────────────────────────────────────────────────────────────────

    /** Full admin detail — supplier details resolved + the excursionref reference names for the row's id sets. */
    public ExcursionView detailsForAdmin(ExcursionRow row) {
        SupplierGateway.SupplierDetailInfo supplier = row.supplierId() == null ? null
                : suppliers.supplier(row.supplierId()).orElse(null);
        return withAudit(detailBase(row), row).supplier(supplierDetails(row.supplierId(), supplier)).build();
    }

    /** Full supplier-portal detail — same as admin but without the supplier block. */
    public ExcursionView detailsForSupplier(ExcursionRow row) {
        return withAudit(detailBase(row), row).build();
    }

    // ── Live shapes (a whole excursion view + the live-projection block) ──────────────────────────────

    /** Full admin detail of a live excursion — the {@link #detailsForAdmin} excursion view plus its live block. */
    public LiveExcursionView liveDetailForAdmin(LiveExcursionDetail detail) {
        return LiveExcursionView.builder()
                .excursion(detailsForAdmin(detail.excursion()))
                .live(live(detail.live()))
                .build();
    }

    /** A page of live cards for the admin listing — see {@link #liveCards}. */
    public Page<LiveExcursionView> liveSummariesForAdmin(
            org.springframework.data.domain.Page<LiveExcursionDetail> details) {
        return liveCards(details);
    }

    /**
     * A page of live storefront cards — each the {@link #summariesForAdmin summary} excursion view <em>plus</em> a
     * few extra marketing fields ({@link ExcursionView#shortDescription() shortDescription},
     * {@link ExcursionView#categories() categories}, {@link ExcursionView#cancellation() cancellation}; the summary
     * already carries {@code childrenAllowed}), so a storefront card can entice a click without a full detail fetch.
     * The card is public-safe (light supplier block, no audit). Supplier and city are resolved once over the whole
     * page (no N+1), same as {@link #summariesForAdmin}.
     */
    private Page<LiveExcursionView> liveCards(
            org.springframework.data.domain.Page<LiveExcursionDetail> details) {
        org.springframework.data.domain.Page<ExcursionRow> rows = details.map(LiveExcursionDetail::excursion);
        Map<UUID, SupplierGateway.SupplierSummaryInfo> supplierById = batchSuppliers(rows);
        Map<UUID, GeographyGateway.CityInfo> cityById = batchCities(rows);
        List<LiveExcursionView> content = details.getContent().stream()
                .map(d -> {
                    ExcursionRow row = d.excursion();
                    ExcursionView excursion = summaryBase(row)
                            .supplier(supplierRef(row.supplierId(), supplierById.get(row.supplierId())))
                            .city(cityFrom(row.cityId(), cityById))
                            // storefront-card extras (beyond the plain summary) — enough to entice a click
                            .shortDescription(row.shortDescription())
                            .categories(categories(row.categoryIds(), row.categoryOrder()))
                            .cancellation(row.cancellation())
                            .build();
                    return LiveExcursionView.builder().excursion(excursion).live(live(d.live())).build();
                })
                .toList();
        return new Page<>(content, details.getNumber(), details.getSize(), details.getTotalElements());
    }

    /** The live-projection block from a {@link LiveExcursionRow} (the DISPLAYED social-proof figures). */
    private static LiveExcursionView.Live live(LiveExcursionRow r) {
        return LiveExcursionView.Live.builder()
                .state(r.state())
                .currency(r.fromPriceCurrency())
                .fromPrice(r.fromPriceAmount())
                .fromPriceAfterOffer(r.fromPriceOfferAmount())
                .offerKind(r.fromPriceOfferKind())
                .bookingCount(r.displayBookingCount())
                .reviewCount(r.displayReviewCount())
                .averageRating(r.displayAverageRating())
                .liveAt(r.liveAt())
                .removedAt(r.removedAt())
                .build();
    }

    /** Every detail field (all content, constraints, resolved references, policies) except the supplier and audit blocks. */
    private ExcursionView.ExcursionViewBuilder detailBase(ExcursionRow row) {
        return ExcursionView.builder()
                .id(row.id())
                .slug(row.slug())
                .title(row.title())
                .type(row.type())
                .status(row.status())
                .transferRequirement(row.transferRequirement())
                .confirmationMode(row.confirmationMode())
                .costCurrency(row.costCurrency())
                .supplierExcursionName(row.supplierExcursionName())
                .city(city(row.cityId()))
                .zoneId(row.zoneId())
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
                .approvedLocales(row.approvedLocales())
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
                .bookingFieldAmendment(row.bookingFieldAmendment())
                .customOrder(new ExcursionView.CustomOrder(!row.categoryOrder().isEmpty(),
                        !row.infoItemOrder().isEmpty(), !row.reviewPointOrder().isEmpty()))
                .cancellation(row.cancellation())
                .childrenPolicies(row.childrenPolicies())
                .areaTransfers(areaTransfers(row.areaTransfers()));
    }

    /**
     * Adds the publication / audit block (rejection + unpublish reasons, publisher + creator + timestamps) — kept
     * out of {@link #detailBase} so a shape that omits audit (e.g. the storefront) can leave it off.
     */
    private static ExcursionView.ExcursionViewBuilder withAudit(
            ExcursionView.ExcursionViewBuilder builder, ExcursionRow row) {
        return builder
                .rejectionNote(row.rejectionNote())
                .unpublishReason(row.unpublishReason())
                .publishedBy(row.publishedBy())
                .publishedAt(row.publishedAt())
                .createdBy(row.createdBy())
                .createdByRole(row.createdByRole())
                .createdAt(row.createdAt())
                .updatedAt(row.updatedAt());
    }

    // ── Supplier resolution ─────────────────────────────────────────────────────────────────────────

    private Map<UUID, SupplierGateway.SupplierSummaryInfo> batchSuppliers(
            org.springframework.data.domain.Page<ExcursionRow> rows) {
        Set<UUID> ids = rows.getContent().stream()
                .map(ExcursionRow::supplierId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return suppliers.summariesByIds(ids).stream()
                .collect(Collectors.toMap(SupplierGateway.SupplierSummaryInfo::id, Function.identity()));
    }

    /** Light supplier block (summary): name / country / logo. Id-only when unresolved. */
    private static ExcursionView.Supplier supplierRef(UUID id, SupplierGateway.SupplierSummaryInfo s) {
        if (s == null) {
            return id == null ? null : ExcursionView.Supplier.builder().id(id).build();
        }
        return ExcursionView.Supplier.builder()
                .id(s.id())
                .companyName(s.companyName())
                .country(s.country())
                .logoImageId(s.logoImageId())
                .build();
    }

    /** Full supplier block (detail): all fields. Id-only when unresolved. */
    private static ExcursionView.Supplier supplierDetails(UUID id, SupplierGateway.SupplierDetailInfo d) {
        if (d == null) {
            return id == null ? null : ExcursionView.Supplier.builder().id(id).build();
        }
        return ExcursionView.Supplier.builder()
                .id(d.id())
                .slug(d.slug())
                .companyName(d.companyName())
                .country(d.country())
                .logoImageId(d.logoImageId())
                .reservationEmail(d.reservationEmail())
                .phone(d.phone())
                .status(d.status())
                .validated(d.validated())
                .build();
    }

    // ── Geography resolution (city + transfer areas, via the geography gateway) ───────────────────────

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

    private ExcursionView.City cityFrom(UUID cityId, Map<UUID, GeographyGateway.CityInfo> byId) {
        if (cityId == null) {
            return null;
        }
        GeographyGateway.CityInfo c = byId.get(cityId);
        return c == null ? new ExcursionView.City(cityId, null, null, null, null) : toCity(c);
    }

    /** Single city lookup (detail / single-summary paths); id-only when it no longer resolves. */
    private ExcursionView.City city(UUID cityId) {
        if (cityId == null) {
            return null;
        }
        return geo.citySummary(cityId)
                .map(ExcursionViewMapper::toCity)
                .orElseGet(() -> new ExcursionView.City(cityId, null, null, null, null));
    }

    private static ExcursionView.City toCity(GeographyGateway.CityInfo c) {
        return new ExcursionView.City(c.id(), c.countryId(), c.slug(), c.name(), c.zoneId());
    }

    private List<ExcursionView.AreaTransfer> areaTransfers(List<ExcursionRow.AreaTransfer> transfers) {
        if (transfers == null || transfers.isEmpty()) {
            return List.of();
        }
        return transfers.stream()
                .map(t -> new ExcursionView.AreaTransfer(
                        t.id(), area(t.areaId()), t.amount(), t.earliestMinutes(), t.latestMinutes()))
                .toList();
    }

    /** Single area lookup (transfers on a detail); id-only when it no longer resolves. */
    private ExcursionView.Area area(UUID areaId) {
        if (areaId == null) {
            return null;
        }
        return geo.areaSummary(areaId)
                .map(a -> new ExcursionView.Area(a.id(), city(a.cityId()), a.slug(), a.name()))
                .orElseGet(() -> new ExcursionView.Area(areaId, null, null, null));
    }

    // ── excursionref resolution (small reference tables — resolved once per call) ────────────────────

    // Order is never the id set's iteration order (a hash set): each list is arranged by RefOrdering — the
    // excursion's own arrangement first, then the reference lists' global order. Same rule as the storefront.

    private List<ExcursionView.NamedRef> categories(Set<UUID> ids, List<UUID> order) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.CategoryInfo> byId = refs.categories().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.CategoryInfo::id, Function.identity()));
        List<ExcursionView.NamedRef> resolved = ids.stream()
                .map(id -> {
                    ExcursionRefGateway.CategoryInfo c = byId.get(id);
                    return c == null ? new ExcursionView.NamedRef(id, null, null)
                            : new ExcursionView.NamedRef(c.id(), c.slug(), c.name());
                })
                .toList();
        return RefOrdering.arrange(resolved, ExcursionView.NamedRef::id, order,
                RefOrdering.globalOrder(ExcursionView.NamedRef::id,
                        ref -> byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null,
                        ExcursionView.NamedRef::slug));
    }

    private List<ExcursionView.NamedRef> tags(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.TagInfo> byId = refs.tags().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.TagInfo::id, Function.identity()));
        return ids.stream()
                .map(id -> {
                    ExcursionRefGateway.TagInfo t = byId.get(id);
                    return t == null ? new ExcursionView.NamedRef(id, null, null)
                            : new ExcursionView.NamedRef(t.id(), t.slug(), t.name());
                })
                .toList();
    }

    /**
     * The info block: the shared references resolved to kind + text (id-only when one no longer resolves) and the
     * excursion's own custom lines, in effective order — the excursion's arrangement, else kind → shared (global
     * rank) → custom (authoring order). One list, so the editor buckets by {@code kind} directly.
     */
    private List<ExcursionView.InfoItemRef> infoItems(Set<UUID> ids, List<ExcursionRow.CustomInfoItem> custom,
            List<UUID> order) {
        Map<UUID, ExcursionRefGateway.InfoItemInfo> byId = ids == null || ids.isEmpty() ? Map.of()
                : refs.infoItems().stream()
                        .collect(Collectors.toMap(ExcursionRefGateway.InfoItemInfo::id, Function.identity()));
        Map<UUID, Integer> authoringIndex = new java.util.HashMap<>();
        List<ExcursionView.InfoItemRef> merged = new java.util.ArrayList<>();
        if (ids != null) {
            for (UUID id : ids) {
                ExcursionRefGateway.InfoItemInfo i = byId.get(id);
                merged.add(i == null ? new ExcursionView.InfoItemRef(id, null, null, false)
                        : new ExcursionView.InfoItemRef(i.id(), i.kind(), i.text(), false));
            }
        }
        if (custom != null) {
            for (ExcursionRow.CustomInfoItem c : custom) {
                authoringIndex.put(c.id(), authoringIndex.size());
                merged.add(new ExcursionView.InfoItemRef(c.id(), c.kind(), c.text(), true));
            }
        }
        return RefOrdering.arrange(merged, ExcursionView.InfoItemRef::id, order,
                RefOrdering.infoOrder(ExcursionView.InfoItemRef::id,
                        ref -> ref.kind() == null ? null : ref.kind().ordinal(),
                        ExcursionView.InfoItemRef::custom,
                        ref -> ref.custom() ? authoringIndex.get(ref.id())
                                : byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null));
    }

    private List<ExcursionView.NamedRef> reviewPoints(Set<UUID> ids, List<UUID> order) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.ReviewPointInfo> byId = refs.reviewPoints().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.ReviewPointInfo::id, Function.identity()));
        List<ExcursionView.NamedRef> resolved = ids.stream()
                .map(id -> {
                    ExcursionRefGateway.ReviewPointInfo rp = byId.get(id);
                    return rp == null ? new ExcursionView.NamedRef(id, null, null)
                            : new ExcursionView.NamedRef(rp.id(), rp.slug(), rp.label());
                })
                .toList();
        return RefOrdering.arrange(resolved, ExcursionView.NamedRef::id, order,
                RefOrdering.globalOrder(ExcursionView.NamedRef::id,
                        ref -> byId.containsKey(ref.id()) ? byId.get(ref.id()).sortOrder() : null,
                        ExcursionView.NamedRef::slug));
    }

    private List<ExcursionView.BookingFieldRef> bookingFields(List<ExcursionRow.BookingField> assignments) {
        if (assignments == null || assignments.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.BookingFieldInfo> byId = refs.bookingFields().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.BookingFieldInfo::id, Function.identity()));
        return assignments.stream()
                .map(a -> {
                    ExcursionRefGateway.BookingFieldInfo f = byId.get(a.bookingFieldId());
                    return new ExcursionView.BookingFieldRef(
                            a.bookingFieldId(),
                            f == null ? null : f.code(),
                            f == null ? null : f.type(),
                            f == null ? null : f.label(),
                            a.required(), a.scope(), a.sortOrder());
                })
                .toList();
    }

    // ── Small helpers ───────────────────────────────────────────────────────────────────────────────

    private static <T> Page<T> page(org.springframework.data.domain.Page<ExcursionRow> rows,
                                    Function<ExcursionRow, T> map) {
        return new Page<>(rows.getContent().stream().map(map).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements());
    }

}
