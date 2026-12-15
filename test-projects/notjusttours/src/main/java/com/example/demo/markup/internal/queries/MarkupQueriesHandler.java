package com.example.demo.markup.internal.queries;

import com.example.demo.iam.UserDirectory;
import com.example.demo.markup.ExcursionTitleSource;
import com.example.demo.markup.MarkupQueries;
import com.example.demo.markup.MarkupSearch;
import com.example.demo.markup.MarkupView;
import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.web.PageClamp;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierView;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read handler for {@link MarkupQueries}: the paged, filterable admin list (active set most-specific first,
 * history newest first) and single-row lookup. Filtering/paging happens in memory over the (small) row set —
 * consistent with the adapter's documented in-memory scope matching; paging exists to bound the response,
 * not the query.
 *
 * <p>Views are enriched with display names, each batch-resolved in a single call: excursion titles through this
 * module's own inbound {@link ExcursionTitleSource} SPI (catalog implements it — the dependency points that way
 * on purpose, see the SPI), supplier names via {@link SupplierQueries#summariesByIds}, acting-admin names via
 * iam's {@link UserDirectory}. All three are {@link ObjectProvider}-optional so the module stays testable in
 * isolation — an absent port simply leaves the names null and the UI falls back to ids. Enrichment runs on the
 * page slice only, so a response costs a fixed handful of queries no matter how long the ladder is, and never
 * one per row.
 */
@Queries
class MarkupQueriesHandler implements MarkupQueries {

    private final MarkupRepository repository;
    private final ObjectProvider<ExcursionTitleSource> excursions;
    private final ObjectProvider<SupplierQueries> suppliers;
    private final ObjectProvider<UserDirectory> users;

    MarkupQueriesHandler(MarkupRepository repository, ObjectProvider<ExcursionTitleSource> excursions,
                         ObjectProvider<SupplierQueries> suppliers, ObjectProvider<UserDirectory> users) {
        this.repository = repository;
        this.excursions = excursions;
        this.suppliers = suppliers;
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MarkupView> search(MarkupSearch criteria) {
        MarkupSearch c = criteria != null ? criteria : new MarkupSearch(false, null, null, 0, 0);

        List<Markup> matched = (c.history() ? historyRows() : activeRows()).stream()
                .filter(m -> c.serviceType() == null || m.serviceType() == c.serviceType())
                .filter(m -> c.supplierId() == null || Objects.equals(m.supplierId(), c.supplierId()))
                .toList();

        int page = Math.max(0, c.page());
        int size = PageClamp.size(c.size());
        int from = Math.min(page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        List<MarkupView> items = enrich(matched.subList(from, to).stream().map(Markup::toView).toList());
        return new Page<>(items, page, size, matched.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MarkupView> byId(UUID id) {
        return repository.findById(id).map(m -> enrich(List.of(m.toView())).getFirst());
    }

    private List<Markup> activeRows() {
        return repository.findAllActive().stream()
                .sorted(Comparator.comparingInt((Markup m) -> m.scope().specificityRank()).reversed()
                        .thenComparing(Comparator.comparing(Markup::createdAt).reversed()))
                .toList();
    }

    private List<Markup> historyRows() {
        return repository.findAllNewestFirst();
    }

    /** Fill in service + supplier + acting-admin display names for one page of raw views. */
    private List<MarkupView> enrich(List<MarkupView> views) {
        Map<UUID, Translated<String>> serviceNames = serviceNames(views);
        Map<UUID, String> supplierNames = supplierNames(views);
        Map<UUID, String> adminNames = adminNames(views);
        return views.stream()
                .map(v -> new MarkupView(
                        v.id(), v.scope(), v.serviceType(), v.serviceId(),
                        v.serviceId() == null ? null : serviceNames.get(v.serviceId()),
                        v.supplierId(), v.supplierId() == null ? null : supplierNames.get(v.supplierId()),
                        v.percentage(), v.note(), v.active(), v.validFrom(), v.validUntil(),
                        v.createdAt(), v.createdByAdminId(),
                        v.createdByAdminId() == null ? null : adminNames.get(v.createdByAdminId()),
                        v.deactivatedAt(), v.deactivatedByAdminId(),
                        v.deactivatedByAdminId() == null ? null : adminNames.get(v.deactivatedByAdminId())))
                .toList();
    }

    /**
     * Excursion titles for the service-scoped rows on this page, in <em>one</em> call through the
     * {@link ExcursionTitleSource} SPI — the alternative, and what the admin UI used to do, is a whole excursion
     * read per row. The SPI answers whatever the excursion's publication state, so a rule staged against a
     * not-yet-published excursion still shows a name. Rows scoped to another service type resolve to nothing
     * here and fall back to the id, as before.
     */
    private Map<UUID, Translated<String>> serviceNames(List<MarkupView> views) {
        ExcursionTitleSource port = excursions.getIfAvailable();
        if (port == null) {
            return Map.of();
        }
        Set<UUID> ids = views.stream()
                .filter(v -> v.serviceType() == ServiceType.EXCURSIONS)
                .map(MarkupView::serviceId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return port.titlesByIds(ids).stream()
                .filter(t -> t.title() != null)
                .collect(Collectors.toMap(ExcursionTitleSource.ExcursionTitle::excursionId,
                        ExcursionTitleSource.ExcursionTitle::title));
    }

    private Map<UUID, String> supplierNames(List<MarkupView> views) {
        SupplierQueries port = suppliers.getIfAvailable();
        if (port == null) {
            return Map.of();
        }
        Set<UUID> ids = views.stream().map(MarkupView::supplierId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return port.summariesByIds(ids).stream()
                .collect(Collectors.toMap(SupplierView.Summary::id, SupplierView.Summary::companyName));
    }

    private Map<UUID, String> adminNames(List<MarkupView> views) {
        UserDirectory port = users.getIfAvailable();
        if (port == null) {
            return Map.of();
        }
        Set<UUID> ids = views.stream()
                .flatMap(v -> java.util.stream.Stream.of(v.createdByAdminId(), v.deactivatedByAdminId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = new HashMap<>();
        for (UUID id : ids) {
            port.findContact(id).ifPresent(contact -> names.put(id,
                    contact.displayName() == null || contact.displayName().isBlank()
                            ? contact.email() : contact.displayName()));
        }
        return names;
    }
}
