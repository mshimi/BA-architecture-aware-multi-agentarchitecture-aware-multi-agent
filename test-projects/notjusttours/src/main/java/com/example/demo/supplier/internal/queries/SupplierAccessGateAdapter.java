package com.example.demo.supplier.internal.queries;

import com.example.demo.shared.web.SupplierAccessGate;
import com.example.demo.supplier.SupplierStatus;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The supplier module's implementation of the shared {@link SupplierAccessGate} (consumed by security): a supplier may
 * act only while it exists and is operationally {@link SupplierStatus#ACTIVE}. Consulted on supplier sign-in
 * and on every {@code @CurrentSupplier} resolution, so suspension/deactivation cuts off portal access
 * immediately — including tokens already in flight (supplier F5). Backed by the indexed scalar status
 * lookup; unknown ids fail closed.
 */
@Component
class SupplierAccessGateAdapter implements SupplierAccessGate {

    private final SupplierReadRepository suppliers;

    SupplierAccessGateAdapter(SupplierReadRepository suppliers) {
        this.suppliers = suppliers;
    }

    @Override
    public boolean allowsSupplierAccess(UUID supplierId) {
        if (supplierId == null) {
            return false;
        }
        return suppliers.findStatusById(supplierId)
                .map(status -> status == SupplierStatus.ACTIVE)
                .orElse(false);
    }
}
