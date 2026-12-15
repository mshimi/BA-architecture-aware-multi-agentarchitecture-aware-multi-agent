package com.example.demo.transfers.internal.infrastructure.external;

import com.example.demo.markup.MarkupProvider;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code markup} module — the single place the transfers storefront resolves the
 * platform markup percentage applied to a supplier's transfer NET price. Wraps {@link MarkupProvider}, confining
 * its {@code MarkupRequest} / {@code MarkupResult} value types and pinning the {@link ServiceType} to
 * {@link ServiceType#TRANSFERS}. A supplier sells a single transfer product, so markup is keyed on the supplier
 * alone (no per-service id). Returns the resolved {@code percentage} as a plain {@link BigDecimal}.
 */
@Component("transfersMarkupGateway")
public class MarkupGateway {

    private final MarkupProvider markup;

    MarkupGateway(MarkupProvider markup) {
        this.markup = markup;
    }

    /** The platform markup percentage for one supplier's transfer (supplier-scoped; no per-service id). */
    public BigDecimal transferMarkupPercent(UUID supplierId) {
        return markup.resolve(new MarkupProvider.MarkupRequest(ServiceType.TRANSFERS, null, supplierId)).percentage();
    }

    /**
     * The markup percentage for a batch of suppliers, keyed by supplier id — resolved in a single call (no N+1).
     * Duplicate ids are collapsed; an empty input yields an empty map.
     */
    public Map<UUID, BigDecimal> transferMarkupPercents(Collection<UUID> supplierIds) {
        List<UUID> distinct = supplierIds.stream().distinct().toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        List<MarkupProvider.MarkupRequest> requests = distinct.stream()
                .map(id -> new MarkupProvider.MarkupRequest(ServiceType.TRANSFERS, null, id))
                .toList();
        List<MarkupProvider.MarkupResult> results = markup.resolve(requests);
        Map<UUID, BigDecimal> bySupplier = new HashMap<>();
        for (int i = 0; i < distinct.size(); i++) {
            bySupplier.put(distinct.get(i), results.get(i).percentage());
        }
        return bySupplier;
    }
}
