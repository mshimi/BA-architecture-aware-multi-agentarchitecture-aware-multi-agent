package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.ExcursionStats;
import com.example.demo.catalog.internal.web.views.ExcursionView;
import com.example.demo.catalog.internal.web.views.ExcursionViewMapper;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.example.demo.shared.web.PageClamp;

/**
 * Supplier read API for excursions ({@code /api/supplier/excursions}; ROLE_SUPPLIER). Serves the supplier
 * shapes of the one {@link ExcursionView} (no supplier block — the caller <em>is</em> the supplier), scoped so a
 * supplier only ever sees its <strong>own</strong> excursions:
 *
 * <ul>
 *   <li>the list forces {@code supplierId} to the authenticated {@link CurrentSupplier}, so another supplier's
 *       rows can never appear (and the free-text {@code name} matches only the supplier-given excursion name,
 *       not the title);</li>
 *   <li>the by-id/slug detail additionally checks ownership and returns {@code 404} for a row owned by another
 *       supplier — not {@code 403} — so it does not even reveal that the excursion exists.</li>
 * </ul>
 *
 * Registration lives in {@link RegisterExcursionSupplierController} (same base path).
 */
@RestController
@RequestMapping("/api/supplier/excursions")
class ExcursionSupplierController {

    private final ExcursionQueries queries;
    private final ExcursionViewMapper mapper;

    ExcursionSupplierController(ExcursionQueries queries, ExcursionViewMapper mapper) {
        this.queries = queries;
        this.mapper = mapper;
    }

    @GetMapping
    Page<ExcursionView> list(
            @RequestParam(required = false) ExcursionType type,
            @RequestParam(required = false) ExcursionStatus status,
            @RequestParam(required = false) TransferRequirement transferRequirement,
            @RequestParam(required = false) Boolean childrenAllowed,
            @RequestParam(required = false) String name,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        ExcursionSearch search = ExcursionSearch.builder()
                .supplierId(supplier.supplierId()) // scoped to the caller — never another supplier's rows
                .type(type)
                .status(status)
                .transferRequirement(transferRequirement)
                .supplierName(name) // a supplier searches only its own given name, not titles
                .childrenAllowed(childrenAllowed)
                .build();
        var rows = queries.getPaginated(search, PageRequest.of(PageClamp.page(page), PageClamp.size(size), Sort.by("createdAt").descending()));
        return mapper.summariesForSupplier(rows);
    }

    /** The caller's own dashboard overview — the same aggregate counts as the admin's, scoped to this supplier. */
    @GetMapping("/stats")
    ExcursionStats stats(@CurrentSupplier UserRole.SupplierRole supplier) {
        return queries.stats(supplier.supplierId());
    }

    /**
     * The full detail of one of the caller's own excursions, by id or (canonical) slug. A row owned by another
     * supplier is treated as not found ({@code 404}) so its existence is not disclosed.
     */
    @GetMapping("/{idOrSlug}")
    ResponseEntity<ExcursionView> detail(@PathVariable String idOrSlug, @CurrentSupplier UserRole.SupplierRole supplier) {
        Optional<UUID> id = asUuid(idOrSlug);
        Optional<ExcursionRow> row = id.isPresent() ? queries.byId(id.get()) : queries.bySlug(idOrSlug);
        return row.filter(r -> isOwnedBy(r, supplier))
                .map(mapper::detailsForSupplier)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Whether the excursion belongs to the authenticated supplier — the guard that keeps a supplier to its own. */
    private static boolean isOwnedBy(ExcursionRow row, UserRole.SupplierRole supplier) {
        return supplier.supplierId().equals(row.supplierId());
    }

    private static Optional<UUID> asUuid(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
