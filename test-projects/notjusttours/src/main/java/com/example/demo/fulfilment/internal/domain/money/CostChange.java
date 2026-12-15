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
 * One figure the cost has been, and the circumstances of it becoming that. Absolute, never a difference. Its
 * own table, separate from the sales history — the two sides have different columns and constraints.
 */
@Entity(name = "FulfilmentCostChange")
@Table(name = "fulfilment_booking_cost_history", indexes = {
        @Index(name = "idx_fulf_cost_hist_booking", columnList = "booking_id")})
public class CostChange {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** The figure as of this change. */
    @Embedded
    private Cost figure;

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

    public Cost figure() {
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

    public static CostChange of(Cost figure, String note, Instant at, UUID by) {
        CostChange change = new CostChange();
        change.id = Ids.newId();
        change.figure = figure;
        change.note = note;
        change.at = at;
        change.by = by;
        return change;
    }
}
