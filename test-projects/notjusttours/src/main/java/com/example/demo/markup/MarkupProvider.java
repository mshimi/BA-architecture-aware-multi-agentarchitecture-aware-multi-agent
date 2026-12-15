package com.example.demo.markup;

import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The {@code markup} module's public read-side port: the surface other modules (catalog pricing) depend on
 * to turn a supplier NET cost into the customer selling price. The markup analogue of the currency conversion
 * port — an interface plus its value types, with the implementation living in {@code internal/infrastructure}.
 *
 * <p>Resolution walks the scope specificity ladder over the active markup set; a request no active row covers
 * yields {@link #DEFAULT_PERCENTAGE} with {@link MarkupScope#DEFAULT} and {@link #DEFAULT_MARKUP_ID}.
 */
public interface MarkupProvider {

    /** The synthetic fallback percentage returned when no active markup row covers a request. Never persisted. */
    BigDecimal DEFAULT_PERCENTAGE = new BigDecimal("50");

    /** Reserved sentinel id reported when the resolver falls back to the synthetic default (not a stored row). */
    UUID DEFAULT_MARKUP_ID = new UUID(0L, 0L);

    /** Whether {@code id} refers to the synthetic default rather than a stored rule. */
    static boolean isDefault(UUID id) {
        return DEFAULT_MARKUP_ID.equals(id);
    }

    /**
     * Resolve a batch of requests, preserving input order. A caller bug (missing supplier id) fails the whole
     * batch rather than being silently defaulted — the synthetic default is for "no rule covers this", not
     * "the caller passed garbage".
     */
    List<MarkupResult> resolve(List<MarkupRequest> requests);

    /** Convenience single-request resolve. */
    default MarkupResult resolve(MarkupRequest request) {
        return resolve(List.of(request)).get(0);
    }

    /**
     * One markup lookup. {@code serviceId} is optional (null): absent means the caller does not key on a
     * specific service (e.g. a supplier-level fee), so only supplier/type/global scopes apply.
     * {@code serviceType} is likewise optional: a null type resolves only the SUPPLIER / GLOBAL rungs —
     * type-carrying probes are skipped so the reported {@link MarkupResult#scope()} is never mislabeled (F3).
     * {@code supplierId} is always required — the supplier is known at every call site.
     */
    record MarkupRequest(ServiceType serviceType, UUID serviceId, UUID supplierId) {}

    /**
     * One resolved markup. {@code percentage} is always populated; a no-match request yields
     * {@link #DEFAULT_PERCENTAGE} with {@link MarkupScope#DEFAULT} and {@link #DEFAULT_MARKUP_ID}.
     */
    record MarkupResult(BigDecimal percentage, MarkupScope scope, UUID markupId) {}
}
