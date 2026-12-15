package com.example.demo.transfers.internal.infrastructure.external;

import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierView;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code supplier} module — the single place the transfers module reads supplier
 * data. Wraps {@link SupplierQueries} and maps its views to the transfers-owned {@link SupplierInfo}, so no
 * {@code supplier}-module type leaks into the rest of the module.
 */
@Component
public class SupplierGateway {

    private final SupplierQueries suppliers;

    SupplierGateway(SupplierQueries suppliers) {
        this.suppliers = suppliers;
    }

    /** The supplier's summary info, if it exists. */
    public Optional<SupplierInfo> supplier(UUID id) {
        return suppliers.supplierSummary(id).map(SupplierGateway::toInfo);
    }

    /** Summary info for the given supplier ids (those that exist) — for batch label resolution. */
    public List<SupplierInfo> suppliers(Collection<UUID> ids) {
        return suppliers.summariesByIds(ids).stream().map(SupplierGateway::toInfo).toList();
    }

    /** Whether the supplier is an active provider that offers the transfers service. */
    public boolean isActiveTransferSupplier(UUID id) {
        return suppliers.isActiveSupplierWithService(id, ServiceType.TRANSFERS);
    }

    private static SupplierInfo toInfo(SupplierView.Summary summary) {
        return new SupplierInfo(summary.id(), summary.companyName());
    }

    /** The transfers module's own view of a supplier: its id and company name. */
    public record SupplierInfo(UUID id, String companyName) {
    }
}
