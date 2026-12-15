package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One figure the sales has been, and the circumstances of it becoming that. Absolute, never a difference — a
 * figure can change currency, and "plus fifteen" across that means nothing.
 *
 * <p>Its own table rather than a JSON list, so finance can ask across bookings.
 */
@Entity(name = "FulfilmentSalesChange")
@Table(name = "fulfilment_booking_sales_history", indexes = {
        @Index(name = "idx_fulf_sales_hist_booking", columnList = "booking_id")})
public class SalesChange {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** The figure as of this change. */
    @Embedded
    private Sales figure;

    /** Why it moved. */
    @Column(name = "note", length = 1000)
    private String note;

    /** When it moved. */
    @Column(name = "at")
    private Instant at;

    /** Who moved it, where a person did. */
    @Column(name = "by")
    private UUID by;

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public Sales figure() {
        return figure;
    }

    public String note() {
        return note;
    }

    public Instant at() {
        return at;
    }

    public UUID by() {
        return by;
    }

    public static SalesChange of(Sales figure, String note, Instant at, UUID by) {
        SalesChange change = new SalesChange();
        change.id = Ids.newId();
        change.figure = figure;
        change.note = note;
        change.at = at;
        change.by = by;
        return change;
    }
}
