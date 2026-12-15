package com.example.demo.supplier;

/**
 * A supplier's operational lifecycle state — a business concept distinct from the admin {@code validated}
 * flag. A supplier starts in {@link #DRAFT} (self-registration) or {@link #ACTIVE} (admin-created), can be
 * {@link #SUSPENDED} (a reversible admin hold carrying a reason note) or {@link #DEACTIVATED}.
 *
 * <p>Part of the {@code supplier} module's public API (module root).
 */
public enum SupplierStatus {

    /** Freshly self-registered, not yet switched on. */
    DRAFT,

    /** Live and operating. */
    ACTIVE,

    /** Temporarily on hold by an admin (carries a reason note); reversible. */
    SUSPENDED,

    /** Switched off by an admin. */
    DEACTIVATED
}
