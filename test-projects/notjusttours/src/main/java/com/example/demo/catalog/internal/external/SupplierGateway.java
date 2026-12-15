package com.example.demo.catalog.internal.external;

import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierView;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code supplier} module — the single place the catalog module reads a supplier:
 * the excursion-provider gate, the light block (name/country/logo) for cards and the full block for the detail
 * pages. Wraps {@link SupplierQueries}, confining {@link SupplierView} and the {@link ServiceType} enum, and maps
 * to the catalog-owned {@link SupplierSummaryInfo}/{@link SupplierDetailInfo} (supplier status flattened to a
 * {@link String}) so no supplier type leaks past this gateway.
 */
@Component("catalogSupplierGateway")
public class SupplierGateway {

    private final SupplierQueries suppliers;

    SupplierGateway(SupplierQueries suppliers) {
        this.suppliers = suppliers;
    }

    /** Whether the supplier exists, is active and offers excursions — the gate before letting it provide one. */
    public boolean isActiveExcursionSupplier(UUID supplierId) {
        return suppliers.isActiveSupplierWithService(supplierId, ServiceType.EXCURSIONS);
    }

    /** A single supplier's light block, if it resolves. */
    public Optional<SupplierSummaryInfo> supplierSummary(UUID id) {
        return suppliers.supplierSummary(id).map(SupplierGateway::toSummary);
    }

    /** The light blocks for these ids, resolved in one batch (unknown ids absent; order unspecified). */
    public List<SupplierSummaryInfo> summariesByIds(Collection<UUID> ids) {
        return suppliers.summariesByIds(ids).stream().map(SupplierGateway::toSummary).toList();
    }

    /** A single supplier's full block, if it resolves. */
    public Optional<SupplierDetailInfo> supplier(UUID id) {
        return suppliers.supplier(id).map(SupplierGateway::toDetail);
    }

    private static SupplierSummaryInfo toSummary(SupplierView.Summary s) {
        return new SupplierSummaryInfo(s.id(), s.companyName(), s.country(), s.logoImageId());
    }

    private static SupplierDetailInfo toDetail(SupplierView.Detail d) {
        return new SupplierDetailInfo(d.id(), d.slug(), d.companyName(), d.country(), d.logoImageId(),
                d.reservationEmail(), d.phone(), d.status().name(), d.validated());
    }

    /** The catalog module's own light view of a supplier: name / country / logo. */
    public record SupplierSummaryInfo(UUID id, String companyName, String country, UUID logoImageId) {
    }

    /** The catalog module's own full view of a supplier (its {@code status} flattened to a {@link String}). */
    public record SupplierDetailInfo(UUID id, String slug, String companyName, String country, UUID logoImageId,
            String reservationEmail, String phone, String status, boolean validated) {
    }
}
