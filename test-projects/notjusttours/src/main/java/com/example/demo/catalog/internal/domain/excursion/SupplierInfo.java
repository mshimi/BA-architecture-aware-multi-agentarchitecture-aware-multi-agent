package com.example.demo.catalog.internal.domain.excursion;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * The owning supplier of an {@link Excursion} — a loose reference by id only.
 *
 * <p>{@code supplierId} points at the {@code supplier} module's aggregate; the modules stay decoupled (no
 * import / FK across the boundary). The supplier's <em>company name</em> is deliberately <strong>not</strong>
 * snapshotted here — it is resolved live from the supplier module when a screen needs it, so it never drifts.
 * The supplier's own name for the excursion is a separate concern ({@code Excursion.supplierExcursionName}).
 */
@Embeddable
public record SupplierInfo(UUID supplierId) implements Serializable {

    public SupplierInfo {
        Objects.requireNonNull(supplierId, "supplierId must not be null");
    }

    public static SupplierInfo of(UUID supplierId) {
        return new SupplierInfo(supplierId);
    }
}
