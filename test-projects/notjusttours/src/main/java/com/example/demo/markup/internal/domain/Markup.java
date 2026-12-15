package com.example.demo.markup.internal.domain;

import com.example.demo.markup.MarkupScope;
import com.example.demo.markup.MarkupView;
import com.example.demo.supplier.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One admin-authored markup record: a percentage plus the scope it applies to. Scope is derived from which of
 * {@code (serviceType, serviceId, supplierId)} are set — a null column means "any" on that dimension.
 *
 * <p>Rows are immutable except for the one-way active → deactivated transition: "editing" a markup is a
 * deactivate + insert (handled in the application layer), so the history accumulates and at most one active
 * row occupies any scope.
 */
@Entity
@Table(name = "markups")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Markup {

    @Id
    @Column(name = "id")
    private UUID id;

    /** Null = "any service type" (supplier-wide or global scope). */
    @Enumerated(EnumType.STRING)
    @Column(name = "service_type")
    private ServiceType serviceType;

    /** Null = "any service". A non-null serviceId requires a non-null serviceType (enforced on create). */
    @Column(name = "service_id")
    private UUID serviceId;

    /** Null = "any supplier". */
    @Column(name = "supplier_id")
    private UUID supplierId;

    @Column(name = "percentage", nullable = false)
    private BigDecimal percentage;

    @Column(name = "note")
    private String note;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** Start of the validity window (inclusive); null = applies since forever. */
    @Column(name = "valid_from")
    private Instant validFrom;

    /** End of the validity window (exclusive); null = applies until replaced. */
    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by_admin_id", nullable = false)
    private UUID createdByAdminId;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_by_admin_id")
    private UUID deactivatedByAdminId;

    private Markup(UUID id, ServiceType serviceType, UUID serviceId, UUID supplierId, BigDecimal percentage,
            String note, Instant validFrom, Instant validUntil, UUID createdByAdminId) {
        this.id = id;
        this.serviceType = serviceType;
        this.serviceId = serviceId;
        this.supplierId = supplierId;
        this.percentage = percentage;
        this.note = note;
        this.active = true;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.createdAt = Instant.now();
        this.createdByAdminId = createdByAdminId;
    }

    /**
     * Author a new active markup row. Invariants (percentage/scope/window/admin) are checked by the
     * application layer. A null {@code validFrom}/{@code validUntil} means unbounded on that side.
     */
    public static Markup create(ServiceType serviceType, UUID serviceId, UUID supplierId, BigDecimal percentage,
            String note, Instant validFrom, Instant validUntil, UUID createdByAdminId) {
        return new Markup(UUID.randomUUID(), serviceType, serviceId, supplierId, percentage,
                note == null || note.isBlank() ? null : note.trim(), validFrom, validUntil, createdByAdminId);
    }

    /** Whether the rule's validity window contains {@code instant} (half-open, null = unbounded). */
    public boolean appliesAt(Instant instant) {
        return (validFrom == null || !instant.isBefore(validFrom))
                && (validUntil == null || instant.isBefore(validUntil));
    }

    /** Whether this row's validity window overlaps {@code [from, until)} (nulls = unbounded). */
    public boolean overlapsWindow(Instant from, Instant until) {
        return windowsOverlap(validFrom, validUntil, from, until);
    }

    /** Half-open window overlap with null meaning ±infinity — the app-side twin of the DB exclusion constraint. */
    public static boolean windowsOverlap(Instant aFrom, Instant aUntil, Instant bFrom, Instant bUntil) {
        boolean aStartsBeforeBEnds = aFrom == null || bUntil == null || aFrom.isBefore(bUntil);
        boolean bStartsBeforeAEnds = bFrom == null || aUntil == null || bFrom.isBefore(aUntil);
        return aStartsBeforeBEnds && bStartsBeforeAEnds;
    }

    /** Flip this row to inactive, recording who and when. Returns {@code false} if it was already inactive. */
    public boolean deactivate(UUID adminId) {
        if (!active) {
            return false;
        }
        this.active = false;
        this.deactivatedAt = Instant.now();
        this.deactivatedByAdminId = adminId;
        return true;
    }

    /** Derive the {@link MarkupScope} classification from which scope columns are set. */
    public MarkupScope scope() {
        boolean hasType = serviceType != null;
        boolean hasService = serviceId != null;
        boolean hasSupplier = supplierId != null;
        if (hasType && hasService && hasSupplier) {
            return MarkupScope.EXACT;
        }
        if (hasType && hasService) {
            return MarkupScope.TYPE_SERVICE;
        }
        if (hasType && hasSupplier) {
            return MarkupScope.TYPE_SUPPLIER;
        }
        if (hasSupplier) {
            return MarkupScope.SUPPLIER;
        }
        if (hasType) {
            return MarkupScope.TYPE;
        }
        return MarkupScope.GLOBAL;
    }

    /** The raw view — display names (service, supplier, admins) are null here; the query handler enriches them. */
    public MarkupView toView() {
        return new MarkupView(id, scope(), serviceType, serviceId, null, supplierId, null, percentage, note, active,
                validFrom, validUntil, createdAt, createdByAdminId, null, deactivatedAt, deactivatedByAdminId, null);
    }

    public UUID id() {
        return id;
    }

    public ServiceType serviceType() {
        return serviceType;
    }

    public UUID serviceId() {
        return serviceId;
    }

    public UUID supplierId() {
        return supplierId;
    }

    public BigDecimal percentage() {
        return percentage;
    }

    public boolean isActive() {
        return active;
    }

    public Instant validFrom() {
        return validFrom;
    }

    public Instant validUntil() {
        return validUntil;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
