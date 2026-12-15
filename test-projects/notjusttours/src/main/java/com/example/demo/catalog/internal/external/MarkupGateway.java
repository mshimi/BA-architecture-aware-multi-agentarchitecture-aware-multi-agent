package com.example.demo.catalog.internal.external;

import com.example.demo.markup.MarkupProvider;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code markup} module — the single place the catalog storefront resolves the
 * platform markup percentage applied to a supplier NET price. Wraps {@link MarkupProvider}, confining its
 * {@code MarkupRequest}/{@code MarkupResult} value types and the {@link ServiceType} enum (always
 * {@link ServiceType#EXCURSIONS} here). Returns the resolved {@code percentage} as a plain {@link BigDecimal}.
 */
@Component("catalogMarkupGateway")
public class MarkupGateway {

    private final MarkupProvider markup;

    MarkupGateway(MarkupProvider markup) {
        this.markup = markup;
    }

    /** The platform markup percentage for one excursion booking. */
    public BigDecimal excursionMarkupPercent(UUID excursionId, UUID supplierId) {
        return markup.resolve(new MarkupProvider.MarkupRequest(ServiceType.EXCURSIONS, excursionId, supplierId))
                .percentage();
    }

    /**
     * The platform markup percentage for a batch of excursions, keyed by excursion id — resolved in a single call
     * (no N+1). An empty input yields an empty map.
     */
    public Map<UUID, BigDecimal> excursionMarkupPercents(List<MarkupTarget> targets) {
        if (targets.isEmpty()) {
            return Map.of();
        }
        List<MarkupProvider.MarkupRequest> requests = targets.stream()
                .map(t -> new MarkupProvider.MarkupRequest(ServiceType.EXCURSIONS, t.excursionId(), t.supplierId()))
                .toList();
        List<MarkupProvider.MarkupResult> results = markup.resolve(requests);
        Map<UUID, BigDecimal> byExcursionId = new HashMap<>();
        for (int i = 0; i < targets.size(); i++) {
            byExcursionId.put(targets.get(i).excursionId(), results.get(i).percentage());
        }
        return byExcursionId;
    }

    /** One excursion (and its supplier) to resolve the markup percentage for. */
    public record MarkupTarget(UUID excursionId, UUID supplierId) {
    }
}
