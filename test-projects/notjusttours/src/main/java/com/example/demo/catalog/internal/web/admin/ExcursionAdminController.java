package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.ExcursionStats;
import com.example.demo.catalog.internal.web.views.ExcursionView;
import com.example.demo.catalog.internal.web.views.ExcursionViewMapper;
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
 * Admin read API for excursions ({@code /api/admin/excursions}; ROLE_ADMIN). Lists the enriched
 * {@link ExcursionView} summary cards (supplier name resolved) and serves the full {@link ExcursionView} detail
 * by id or slug — both admin shapes of the one view type. The catalog-only {@link ExcursionQueries} does the
 * paging/filtering; {@link ExcursionViewMapper} adds the cross-module names. Registration lives in
 * {@link RegisterExcursionAdminController} (same base path).
 */
@RestController
@RequestMapping("/api/admin/excursions")
class ExcursionAdminController {

    private final ExcursionQueries queries;
    private final ExcursionViewMapper mapper;

    ExcursionAdminController(ExcursionQueries queries, ExcursionViewMapper mapper) {
        this.queries = queries;
        this.mapper = mapper;
    }

    @GetMapping
    Page<ExcursionView> list(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) ExcursionType type,
            @RequestParam(required = false) ExcursionStatus status,
            @RequestParam(required = false) TransferRequirement transferRequirement,
            @RequestParam(required = false) Boolean childrenAllowed,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) java.util.List<String> sort,

            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        ExcursionSearch search = ExcursionSearch.builder()
                .supplierId(supplierId)
                .type(type)
                .transferRequirement(transferRequirement)
                .title(name)
                .supplierName(name)
                .childrenAllowed(childrenAllowed)
                .status(status)
                .build();
        var rows = queries.getPaginated(search,
                PageRequest.of(PageClamp.page(page), PageClamp.size(size), parseSort(sort)));
        return mapper.summariesForAdmin(rows);
    }

    /**
     * The grid's {@code sort} tokens ({@code field} or {@code field,asc|desc}, primary first) as a
     * {@link Sort}. The sortable set is the query layer's whitelist (status / type / createdAt / updatedAt /
     * name — real columns only; an unknown field is refused there as 400). Empty ⇒ newest first, the order
     * the list always had.
     */
    private static Sort parseSort(java.util.List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return Sort.by("createdAt").descending();
        }
        java.util.List<Sort.Order> orders = new java.util.ArrayList<>();
        for (String token : tokens) {
            String[] parts = token.split(",");
            String property = parts[0].trim();
            if (property.isEmpty()) {
                throw new IllegalArgumentException("empty sort property");
            }
            boolean descending = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim());
            orders.add(descending ? Sort.Order.desc(property) : Sort.Order.asc(property));
        }
        return Sort.by(orders);
    }

    /**
     * The dashboard overview — aggregate counts across the whole catalog (total + per status / type / transfer,
     * plus limited / children-allowed / distinct-supplier tallies), so the admin gets the picture in one call
     * instead of deriving it from a page of results. A literal path, so it is matched ahead of {@code /{idOrSlug}}.
     */
    @GetMapping("/stats")
    ExcursionStats stats() {
        return queries.stats(null); // whole catalog — the admin sees everyone's excursions
    }

    /**
     * The full detail by id or by (canonical) slug — the single path segment is looked up by id when it parses
     * as a {@link UUID}, otherwise by slug (a slug is never a UUID). Two separate {@code @GetMapping("/{…}")}
     * methods would be an ambiguous mapping (the variable name doesn't distinguish routes).
     */
    @GetMapping("/{idOrSlug}")
    ResponseEntity<ExcursionView> detail(@PathVariable String idOrSlug) {
        Optional<UUID> id = asUuid(idOrSlug);
        Optional<ExcursionRow> row = id.isPresent() ? queries.byId(id.get()) : queries.bySlug(idOrSlug);
        return row.map(mapper::detailsForAdmin)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static Optional<UUID> asUuid(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
