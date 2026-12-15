package com.example.demo.supplier;

import com.example.demo.shared.Page;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read (query) side of the {@code supplier} module — the public API other modules and the admin UI use to
 * look up suppliers. An implementation lives under {@code internal/queries}.
 *
 * <p>The {@code iam} module uses {@link #isActiveSupplier(UUID)} to validate the target supplier before
 * promoting a user to the {@code SUPPLIER} role (see {@code ChangeUserRoleUseCase}).
 */
public interface SupplierQueries {

    /**
     * Whether the supplier with {@code supplierId} exists and is currently active. Present {@code true}
     * when {@link SupplierStatus#ACTIVE}, present {@code false} when the supplier exists but is not
     * active, and empty when no supplier has that id — so callers can distinguish "inactive" from
     * "unknown" and fail closed on the latter. (Was a tri-state {@code Boolean} whose {@code null}
     * auto-unboxed to an NPE in a careless condition — F9.)
     */
    Optional<Boolean> isActiveSupplier(UUID supplierId);

    /**
     * Whether the supplier exists, is {@link SupplierStatus#ACTIVE} and offers {@code service} — the gate
     * other modules (e.g. {@code catalog}) use before letting a supplier provide that kind of work. Returns
     * {@code false} for an unknown / inactive supplier or one that does not offer the service.
     */
    boolean isActiveSupplierWithService(UUID supplierId, ServiceType service);

    /** Flexible admin list: filter (text + status + validated + service), sort, paginate. */
    Page<SupplierView> search(SupplierSearch criteria, boolean detailed);

    /** A single supplier as a lightweight {@link SupplierView.Summary}. */
    Optional<SupplierView.Summary> supplierSummary(UUID id);

    /**
     * Summaries of the suppliers with these ids — the batch lookup a page of foreign rows uses to resolve
     * supplier names in one call (no N+1). Unknown ids are simply absent; order is unspecified.
     */
    List<SupplierView.Summary> summariesByIds(Collection<UUID> ids);

    /** A single supplier as the full {@link SupplierView.Detail}. */
    Optional<SupplierView.Detail> supplier(UUID id);

    /**
     * Suppliers that may be picked as the provider of work — {@code ACTIVE} and {@code validated} — for the
     * supplier combobox. When {@code service} is non-null, only suppliers offering it are returned.
     */
    List<SupplierView.Summary> selectable(ServiceType service);
}
