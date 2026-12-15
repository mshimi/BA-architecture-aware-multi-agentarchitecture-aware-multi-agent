package com.example.demo.transferref.internal.queries;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.TransferReviewPointView;
import com.example.demo.transferref.VehicleView;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.example.demo.shared.web.PageClamp;

/**
 * Read-side handler implementing the module's single {@link TransferRefQueries}, backed by
 * {@link VehicleReadRepository}. Builds the DB {@link Pageable} (clamped page/size + sort) and maps Spring's page
 * to the shared {@link Page}. Supplier reads are forced to active vehicles regardless of the requested filter.
 */
@Queries
class TransferRefQueriesHandler implements TransferRefQueries {

    private final VehicleReadRepository vehicles;
    private final TransferExtraReadRepository extras;
    private final TransferReviewPointReadRepository reviewPoints;

    TransferRefQueriesHandler(VehicleReadRepository vehicles, TransferExtraReadRepository extras,
                              TransferReviewPointReadRepository reviewPoints) {
        this.vehicles = vehicles;
        this.extras = extras;
        this.reviewPoints = reviewPoints;
    }

    @Override
    public Page<VehicleView.Admin> searchVehicles(TransferRefSearch.Vehicle criteria) {
        TransferRefSearch.Vehicle c = normalize(criteria);
        return toPage(vehicles.searchAdmin(like(c.query()), c.active(), c.category(), pageable(c)));
    }

    @Override
    public Page<VehicleView.Supplier> searchActiveVehicles(TransferRefSearch.Vehicle criteria) {
        TransferRefSearch.Vehicle c = normalize(criteria);
        // Suppliers only ever see active vehicles — force it regardless of the requested filter.
        return toPage(vehicles.searchSupplier(like(c.query()), Boolean.TRUE, c.category(), pageable(c)));
    }

    @Override
    public Optional<VehicleView.Admin> vehicle(UUID id) {
        return vehicles.findAdminById(id);
    }

    @Override
    public Optional<VehicleView.Supplier> activeVehicle(UUID id) {
        return vehicles.findActiveById(id);
    }

    // ── TransferExtra (translated title → filter/sort/paginate in memory over the small reference set) ──────────

    @Override
    public Page<TransferExtraView> searchExtras(TransferRefSearch.TransferExtra criteria) {
        TransferRefSearch.TransferExtra c = criteria != null ? criteria
                : new TransferRefSearch.TransferExtra(null, null, null, false, 0, 0);
        String query = normalizeText(c.query());
        TransferRefSearch.TransferExtra.Sort sort = c.sort() != null ? c.sort()
                : TransferRefSearch.TransferExtra.Sort.TITLE;

        List<TransferExtraView> matched = extras.findAllViews().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> query.isEmpty()
                        || translationMatches(v.title(), query) || translationMatches(v.description(), query))
                .sorted(direction(switch (sort) {
                    case TITLE -> Comparator.comparing(
                            TransferRefQueriesHandler::englishTitle, String.CASE_INSENSITIVE_ORDER);
                    case PAX_VALUE -> Comparator.comparingDouble(TransferExtraView::paxValue);
                }, c.desc()))
                .toList();
        return slice(matched, c.page(), c.size());
    }

    @Override
    public Optional<TransferExtraView> extra(UUID id) {
        return extras.findViewById(id);
    }

    @Override
    public List<TransferExtraView> activeExtras() {
        return extras.findAllViews().stream()
                .filter(TransferExtraView::active)
                // Bulkiest first: the extras that actually change which vehicle can take the journey are the
                // ones worth seeing at the top of a short list. Id breaks ties so the order never wobbles
                // between requests, which a storefront form would show as options jumping about.
                .sorted(Comparator.comparingDouble(TransferExtraView::paxValue).reversed()
                        .thenComparing(TransferExtraView::id))
                .toList();
    }

    // ── TransferReviewPoint (translated label + JSON route rules → all of it in memory, small set) ────────

    @Override
    public Page<TransferReviewPointView.Detail> searchTransferReviewPoints(
            TransferRefSearch.TransferReviewPoint criteria) {
        TransferRefSearch.TransferReviewPoint c = criteria != null ? criteria
                : new TransferRefSearch.TransferReviewPoint(null, null, null, false, 0, 0);
        String query = normalizeText(c.query());
        TransferRefSearch.TransferReviewPoint.Sort sort = c.sort() != null ? c.sort()
                : TransferRefSearch.TransferReviewPoint.Sort.SORT_ORDER;

        List<TransferReviewPointView.Detail> matched = reviewPoints.findAllDetails().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> query.isEmpty()
                        || v.slug().toLowerCase(Locale.ROOT).contains(query) || translationMatches(v.label(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(
                            TransferReviewPointView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SORT_ORDER -> Comparator.comparingInt(TransferReviewPointView.Detail::sortOrder)
                            .thenComparing(TransferReviewPointView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return slice(matched, c.page(), c.size());
    }

    @Override
    public Optional<TransferReviewPointView.Detail> transferReviewPoint(UUID id) {
        return reviewPoints.findAllDetails().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public List<TransferReviewPointView.Summary> activeTransferReviewPoints() {
        return reviewPoints.findAllDetails().stream()
                .filter(TransferReviewPointView.Detail::active)
                .map(TransferRefQueriesHandler::summaryOf)
                .toList();
    }

    @Override
    public List<TransferReviewPointView.Summary> transferReviewPointsForRoute(LocationType start,
                                                                              LocationType target) {
        return reviewPoints.findAllDetails().stream()
                .filter(TransferReviewPointView.Detail::active)
                .filter(v -> v.appliesTo(start, target))
                .map(TransferRefQueriesHandler::summaryOf)
                .toList();
    }

    private static TransferReviewPointView.Summary summaryOf(TransferReviewPointView.Detail detail) {
        return new TransferReviewPointView.Summary(detail.id(), detail.slug(), detail.iconKey(), detail.label(),
                detail.routes());
    }

    private static String normalizeText(String query) {
        return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean translationMatches(Translated<String> text, String query) {
        return text != null && text.raw().values().stream()
                .anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(query));
    }

    /**
     * The title-sort key: English, else the first non-null translation in {@link Language} enum order —
     * deterministic, unlike the map-iteration-order fallback that could shuffle a title-sorted page between
     * requests for legacy rows without English (F6).
     */
    private static String englishTitle(TransferExtraView view) {
        if (view.title() == null) {
            return "";
        }
        String english = view.title().raw().get(Language.ENGLISH);
        if (english != null) {
            return english;
        }
        return view.title().raw().entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .min(java.util.Map.Entry.comparingByKey())
                .map(java.util.Map.Entry::getValue)
                .orElse("");
    }

    private static <T> Comparator<T> direction(Comparator<T> base, boolean desc) {
        return desc ? base.reversed() : base;
    }

    private static <T> Page<T> slice(List<T> all, int rawPage, int rawSize) {
        int page = Math.max(0, rawPage);
        int size = rawSize <= 0 ? 20 : Math.min(rawSize, 100);
        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        return new Page<>(all.subList(from, to), page, size, all.size());
    }

    private static TransferRefSearch.Vehicle normalize(TransferRefSearch.Vehicle c) {
        return c != null ? c : new TransferRefSearch.Vehicle(null, null, null, null, false, 0, 0);
    }

    /** Build the LIKE pattern: lower-cased and {@code %}-wrapped, or {@code null} for no text filter. */
    private static String like(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        return "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static Pageable pageable(TransferRefSearch.Vehicle c) {
        int page = PageClamp.page(c.page());
        int size = PageClamp.size(c.size());
        String property = c.sort() == TransferRefSearch.Vehicle.Sort.MODEL ? "model" : "make";
        Sort sort = Sort.by(c.desc() ? Sort.Direction.DESC : Sort.Direction.ASC, property);
        return PageRequest.of(page, size, sort);
    }

    private static <T> Page<T> toPage(org.springframework.data.domain.Page<T> page) {
        return new Page<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
