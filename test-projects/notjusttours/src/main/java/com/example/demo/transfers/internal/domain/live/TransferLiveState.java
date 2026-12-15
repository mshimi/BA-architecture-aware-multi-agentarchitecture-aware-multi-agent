package com.example.demo.transfers.internal.domain.live;

/**
 * The lifecycle state of a {@link TransferLive} projection row. A row moves one way only ({@code LIVE → REMOVED})
 * and is never edited back — going live again after removal mints a <em>fresh</em> row. So a trip accumulates
 * many {@code REMOVED} history rows beside at most one {@code LIVE} row (the "is this trip publicly sellable"
 * predicate). Mirrors the catalog module's {@code live.State}.
 */
public enum TransferLiveState {

    /** Publicly sellable — the trip is visible/bookable in the storefront. */
    LIVE,

    /** No longer sellable — the row is retained for history but hidden from the storefront. */
    REMOVED
}
