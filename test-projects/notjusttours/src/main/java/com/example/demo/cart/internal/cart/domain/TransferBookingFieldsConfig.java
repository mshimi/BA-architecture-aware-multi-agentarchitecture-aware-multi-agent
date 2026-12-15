package com.example.demo.cart.internal.cart.domain;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The global set of admin-managed booking fields applied to <strong>every</strong> transfer — the general (non
 * place-specific) traveller info collected once per transfer booking (main traveller only). A JPA entity with a
 * well-known singleton default row, mirroring {@link CartConfig}: each {@link Assignment} references a reusable
 * {@code excursionref} booking-field definition by id, with the transfer-wide {@code required} flag and display
 * {@code sortOrder}; the scope is always {@code PER_BOOKING}, so it is not stored per assignment.
 *
 * <p>The active config is the most recently created row; {@link #defaultConfig()} supplies the built-in default (no
 * fields assigned) used until an admin configures the set. The per-leg airport/hotel logistics fields are <em>not</em>
 * here — those are built-in and generated per booking from each leg's place type (see {@code TransferContextualFields}).
 */
@Entity
@Table(name = "transfer_booking_fields_configs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferBookingFieldsConfig {

    /** The fixed id of the singleton default configuration. */
    private static final UUID DEFAULT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Id
    private UUID id;

    /** The ordered global field assignments (excursionref field id + required + order), stored as JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assignments")
    private List<Assignment> assignments;

    /** When this configuration was created — the newest row is the active one. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private TransferBookingFieldsConfig(UUID id, List<Assignment> assignments) {
        this.id = id;
        this.assignments = assignments == null ? List.of() : List.copyOf(assignments);
        this.createdAt = Instant.now();
    }

    /** The built-in default — no fields assigned until an admin configures the set, under the singleton id. */
    public static TransferBookingFieldsConfig defaultConfig() {
        return new TransferBookingFieldsConfig(DEFAULT_ID, List.of());
    }

    /** A new stored configuration with the given ordered {@code assignments} (a fresh id — the newest becomes active). */
    public static TransferBookingFieldsConfig of(List<Assignment> assignments) {
        return new TransferBookingFieldsConfig(Ids.newId(), assignments);
    }

    public UUID id() {
        return id;
    }

    /** The ordered global field assignments; never null. */
    public List<Assignment> assignments() {
        return assignments == null ? List.of() : List.copyOf(assignments);
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** Whether this is the built-in default (never persisted, replaced by a stored row when an admin saves). */
    public boolean isDefault() {
        return DEFAULT_ID.equals(id);
    }

    /**
     * One assigned global field: the reusable {@code excursionref} booking-field id, whether it is required for every
     * transfer, and its display order. The scope is always {@code PER_BOOKING} (main traveller).
     */
    public record Assignment(UUID bookingFieldId, boolean required, int sortOrder) {

        public Assignment {
            Objects.requireNonNull(bookingFieldId, "bookingFieldId must not be null");
        }
    }
}
