package com.example.demo.catalog.internal.domain.commercials.stopsale;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.BatchSize;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * A supplier's explicit instruction to SHUT a set of departures, independent of any schedule — the counterpart
 * to the additive schedule model (schedules only add seats; a stop-sale is the only way to close departures).
 *
 * <p>It shuts one or more {@link Period}s — each an inclusive date range with its own start-time slots (no slots
 * = the whole of each day) — with a required reason. The periods are held in their own table (an
 * {@code @ElementCollection}). Its lifecycle mirrors the other commercial entities: it is created {@code ACTIVE}
 * and retired via {@link #deactivate()} (kept, with its {@code deactivatedAt}, so the record survives) rather than
 * deleted. A standalone entity (own id, loose excursion ref); build via {@link #create}.
 */
@Entity
@Table(name = "excursion_stop_sales")
@jakarta.persistence.EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StopSale extends AbstractAggregateRoot<StopSale> {

    @Id
    private UUID id;

    /**
     * Optimistic-lock guard (I1). The aggregate is saved by rewriting every part it holds, so an admin editing one
     * part writes back their stale copies of the parts they did not touch — silently reverting a colleague's
     * committed change. With a version the stale write fails instead. { Long} so rows written before the
     * column existed load as null.
     */
    @Version
    @Column(name = "version")
    private Long version;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /**
     * The closed periods (at least one), stored in the {@code excursion_stop_sale_periods} table. Fetched
     * <strong>eagerly</strong>: the commercials aggregate is assembled once and Caffeine-cached, then its
     * departure logic ({@link #covers}) reads {@code periods} outside any session — a lazy collection would
     * throw {@code LazyInitializationException}, so the aggregate must be fully materialised at load.
     */
    // Batched so loading an excursion's stop sales doesn't issue one periods query per row (B5).
    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "excursion_stop_sale_periods", joinColumns = @JoinColumn(name = "stop_sale_id"))
    private List<Period> periods = new ArrayList<>();

    @Column(name = "reason", nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private StopSaleStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Who created this row (JPA auditing, the finance pilot's convention); null = a system path. */
    @org.springframework.data.annotation.CreatedBy
    @jakarta.persistence.Column(name = "created_by", updatable = false)
    private java.util.UUID createdBy;

    /**
     * Who last wrote the row. These rows are immutable, so the only post-create write is the lifecycle flip —
     * making this the answer to "who retired it?" whenever the row is inactive/withdrawn.
     */
    @org.springframework.data.annotation.LastModifiedBy
    @jakarta.persistence.Column(name = "updated_by")
    private java.util.UUID updatedBy;


    private StopSale(UUID id, UUID excursionId, List<Period> periods, String reason) {
        this.id = id;
        this.excursionId = excursionId;
        this.periods = periods;
        this.reason = reason;
        this.status = StopSaleStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    /**
     * Build a fresh stop-sale (new id) owned by the given excursion. Requires a non-blank reason and at least one
     * period; each period validates its own date range and canonicalises its start times.
     */
    public static StopSale create(UUID excursionId, StopSaleInput in) {
        if (excursionId == null) {
            throw new CommercialsException.InvalidStopSale("an excursion id is required");
        }
        String reason = in.reason() == null ? "" : in.reason().trim();
        if (reason.isBlank()) {
            throw new CommercialsException.InvalidStopSale("a stop-sale reason is required");
        }
        if (in.periods().isEmpty()) {
            throw new CommercialsException.InvalidStopSale("a stop-sale needs at least one period");
        }
        List<Period> periods = new ArrayList<>(in.periods().size());
        for (PeriodInput p : in.periods()) {
            periods.add(Period.of(p.from(), p.to(), p.startTimes()));
        }
        return new StopSale(UUID.randomUUID(), excursionId, periods, reason);
    }

    // ── Behaviour ─────────────────────────────────────────────────────────────────────────────────────

    /** Whether this stop-sale shuts the given departure — i.e. any of its periods covers {@code (date, slot)}. */
    public boolean covers(LocalDate date, LocalTime slot) {
        return periods.stream().anyMatch(p -> p.covers(date, slot));
    }

    /** The latest date any period covers, if any (used to decide whether the stop-sale is still relevant). */
    public Optional<LocalDate> lastDate() {
        return periods.stream().map(Period::to).max(LocalDate::compareTo);
    }

    /** Mark the stop-sale inactive (no-op if already inactive), re-opening its departures. Reports if it changed. */
    public boolean deactivate() {
        if (!status.isActive()) {
            return false;
        }
        status = StopSaleStatus.INACTIVE;
        deactivatedAt = Instant.now();
        return true;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public List<Period> periods() {
        return List.copyOf(periods);
    }

    public String reason() {
        return reason;
    }

    /** The stop-sale's lifecycle status (see {@link StopSaleStatus}). */
    public StopSaleStatus status() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }

    /** The admin who created this row (audited); null for system-created rows. */
    public java.util.UUID createdBy() {
        return createdBy;
    }

    /** The admin who last wrote the row — for these immutable rows, whoever flipped its lifecycle. */
    public java.util.UUID updatedBy() {
        return updatedBy;
    }

}
