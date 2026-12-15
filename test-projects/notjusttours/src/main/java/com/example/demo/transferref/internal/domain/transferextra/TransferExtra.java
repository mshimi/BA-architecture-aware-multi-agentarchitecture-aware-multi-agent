package com.example.demo.transferref.internal.domain.transferextra;

import com.example.demo.transferref.TransferRefEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a transfer extra — an admin-curated add-on a transfer can carry (e.g. a bicycle, a surfboard,
 * a child seat). Identified by a UUID, it holds translated {@link TransferExtraContent content} (title +
 * description), its physical {@link Dimensions size}, a {@code paxValue} (a numeric per-extra value) and an
 * {@code active} flag. It starts inactive and is made assignable via {@link #activate()}.
 *
 * <p>Every mutation registers a {@link TransferRefEvent.TransferExtraStateChanged}; content / spec changes
 * (register / content / specs) additionally register a {@link TransferRefEvent.TransferExtraContentChanged}.
 * No getters — the read side projects the columns directly.
 */
@Entity
@Table(name = "transfer_extras")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferExtra extends AbstractAggregateRoot<TransferExtra> {

    @Id
    private UUID id;

    @Embedded
    private TransferExtraContent content;

    @Embedded
    private Dimensions dimensions;

    /** A numeric pax value for the extra (e.g. the passenger-capacity it consumes). */
    @Column(name = "pax_value", nullable = false)
    private double paxValue;

    /** Whether the extra is active and therefore assignable. Starts {@code false}. */
    private boolean active;

    /** Register a new (inactive) transfer extra with a caller-supplied identity. */
    public static TransferExtra register(UUID id, TransferExtraContent content, Dimensions dimensions,
                                         double paxValue) {
        TransferExtra extra = new TransferExtra();
        extra.id = Objects.requireNonNull(id, "id");
        extra.content = Objects.requireNonNull(content, "content");
        extra.dimensions = Objects.requireNonNull(dimensions, "dimensions");
        extra.paxValue = requireNonNegative(paxValue);
        extra.active = false;
        extra.contentTouched();
        return extra;
    }

    /** Replace the translated title / description. */
    public void updateContent(TransferExtraContent content) {
        this.content = Objects.requireNonNull(content, "content");
        contentTouched();
    }

    /** Replace the physical size and pax value. */
    public void updateSpecs(Dimensions dimensions, double paxValue) {
        this.dimensions = Objects.requireNonNull(dimensions, "dimensions");
        this.paxValue = requireNonNegative(paxValue);
        contentTouched();
    }

    /**
     * Transfers consume {@code paxValue} as a pax weight — a negative value must not slip in through a
     * non-web caller (the Excel importer bypasses the web-edge bean validation), so the guard lives here,
     * mirroring {@link Dimensions#of} (F3).
     */
    private static double requireNonNegative(double paxValue) {
        if (paxValue < 0) {
            throw new IllegalArgumentException("paxValue must not be negative");
        }
        return paxValue;
    }

    public void activate() {
        if (!active) {
            active = true;
            touch();
        }
    }

    public void deactivate() {
        if (active) {
            active = false;
            touch();
        }
    }

    private void touch() {
        registerEvent(new TransferRefEvent.TransferExtraStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new TransferRefEvent.TransferExtraContentChanged(id));
    }
}
