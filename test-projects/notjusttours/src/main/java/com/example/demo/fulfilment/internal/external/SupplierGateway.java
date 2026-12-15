package com.example.demo.fulfilment.internal.external;

import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierView;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code supplier} module — the single place fulfilment turns a supplier id into
 * something a person can read. Wraps {@link SupplierQueries}, confining {@code SupplierView}.
 *
 * <p>Resolved at read time rather than frozen into the booking, unlike the excursion title and city: a company's
 * name is not part of what was sold, and an ops board that still showed last year's trading name would be
 * actively unhelpful — the point of the name is to know who to telephone <em>now</em>.
 */
@Component("fulfilmentSupplierGateway")
public class SupplierGateway {

    private final SupplierQueries suppliers;

    public SupplierGateway(SupplierQueries suppliers) {
        this.suppliers = suppliers;
    }

    /**
     * Company names for {@code supplierIds}, keyed by id — one query for a whole page rather than one per row.
     *
     * <p>Ids that name nothing are simply absent from the result. A supplier can be removed while its bookings
     * remain, and a list that failed rather than showing the rest of the day would be the wrong trade.
     */
    public Map<UUID, String> namesByIds(Collection<UUID> supplierIds) {
        Set<UUID> ids = supplierIds.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return suppliers.summariesByIds(ids).stream()
                .filter(summary -> summary.companyName() != null)
                .collect(Collectors.toMap(SupplierView.Summary::id, SupplierView.Summary::companyName,
                        (first, second) -> first));
    }

    /** Identity-friendly lookup for a single page's worth of rows. */
    public Function<UUID, String> nameResolver(Collection<UUID> supplierIds) {
        Map<UUID, String> names = namesByIds(supplierIds);
        return id -> id == null ? null : names.get(id);
    }
}
