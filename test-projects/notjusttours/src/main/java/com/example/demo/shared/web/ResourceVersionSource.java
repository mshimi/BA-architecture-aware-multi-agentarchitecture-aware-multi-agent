package com.example.demo.shared.web;

/**
 * One cacheable read surface's current version, stamped onto every {@code /api/**} response so a client can tell
 * whether what it already holds is still current without fetching it again.
 *
 * <p>Three implementations exist, one per surface a client caches independently — content
 * ({@code X-Content-Version}), the language list ({@code X-Language-Version}) and the sales-currency list
 * ({@code X-Currency-Version}). They are separate headers so that adding a language does not invalidate every
 * device's cached page content.
 *
 * <p><strong>Declared here, implemented in the feature modules.</strong> The filter that writes the headers lives in
 * {@code shared}, but {@code content} already depends heavily on {@code shared} (its translated values come from
 * here), so a {@code shared → content} import would close a module cycle. Inverting it — {@code shared} declares,
 * the owning module implements — is the same shape as {@link AdminPermissionSource} and {@link SupplierAccessGate},
 * and keeps each version's definition next to the data it describes. Consumed through {@code ObjectProvider}, so a
 * context without one of those modules simply omits that header.
 *
 * <p><strong>The value is a fingerprint of what is served, not a timestamp or a counter.</strong> That is what makes
 * it survive the two things a timestamp does not: a page reset deletes its row (so {@code max(updated_at)} can move
 * backwards onto a value clients already hold), and FAQs carry no timestamp column at all (so a FAQ edit followed by
 * a redeploy would silently restore an old version and strand every client on stale content). Being derived from
 * state also means every instance computes the same value, so this adds nothing to the single-instance assumptions
 * recorded in {@code docs/performance/README.md}.
 *
 * <h2>Contract for clients</h2>
 *
 * <p>A <strong>missing header means "unknown", never "unchanged"</strong>. A client that reads absence as "my cache
 * is current" goes permanently stale the moment the filter is switched off or a version has not been computed yet.
 * Absent header → behave exactly as if there were no versioning at all, and fetch.
 *
 * <p>Compare for equality only. The value is opaque: do not parse it, order it, or infer age from it.
 */
public interface ResourceVersionSource {

    /** The response header this version is written to, e.g. {@code X-Content-Version}. Constant for the lifetime. */
    String headerName();

    /**
     * The current version, or {@code null} when it has not been computed yet (before the first calculation completes
     * at startup), in which case the header is omitted.
     *
     * <p>Called on <strong>every</strong> API response, so it must return a field. Implementations must never query
     * the database, take a contended lock, or otherwise block here — the value is recomputed off the request path
     * when the underlying data changes.
     */
    String version();
}
