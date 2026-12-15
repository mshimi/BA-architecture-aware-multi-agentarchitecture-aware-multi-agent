package com.example.demo.shared.web;

import java.util.UUID;

/**
 * "May this supplier still act?" — implemented by the {@code supplier} module (over its status lookup)
 * and consulted by the {@code security} module wherever a supplier principal is honored: at supplier
 * sign-in (token issue) and on every {@code @CurrentSupplier} resolution. This is what makes suspending
 * or deactivating a supplier effective immediately: JWTs are stateless and a suspended supplier's token
 * (or its sliding renewal, which copies claims) stays signature-valid, so revocation has to happen where
 * the role is <em>used</em>, not where it was minted (supplier F5).
 *
 * <p>Lives in {@code shared} (like {@link CustomerPrincipal}) because neither party may depend on the
 * other: {@code iam} depends on {@code supplier} (role-promotion gate) and {@code security} depends on
 * {@code iam}, so a supplier → security edge would close a module cycle.
 *
 * <p>The bean is optional ({@code ObjectProvider} on the consumer side) purely for test slices that run
 * without the supplier module; the full application always provides it. When present, an unknown supplier
 * id fails closed.
 */
public interface SupplierAccessGate {

    /** Whether the supplier exists and is currently allowed to act (operationally {@code ACTIVE}). */
    boolean allowsSupplierAccess(UUID supplierId);
}
