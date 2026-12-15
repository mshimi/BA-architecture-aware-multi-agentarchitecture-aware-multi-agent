package com.example.demo.cart.internal.cart.domain;

import jakarta.persistence.EnumType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * The lifecycle state of a {@link CartItem} — an embedded value object holding the current status and the
 * lifecycle timestamps: {@code createdAt} (when it was created), {@code validUntil} (the expiry deadline) and
 * {@code expiredAt} (when it actually expired). The set of statuses is an <strong>internal, private</strong> enum:
 * callers work through the behaviour ({@link #isActive()} / {@link #isExpired()} / {@link #expire()}), never the
 * raw enum.
 */
@Embeddable
public class State implements Serializable {

    /** The internal, hidden set of cart-item statuses. */
    private enum Status {
        ACTIVE,
        EXPIRED
    }

    @Enumerated(EnumType.STRING)
    private Status status;

    private Instant createdAt;

    /** The expiry deadline — the item is considered expired once this instant has passed. */
    private Instant validUntil;

    private Instant expiredAt;

    protected State() {
        // for JPA
    }

    private State(Status status, Instant createdAt, Instant validUntil) {
        this.status = status;
        this.createdAt = createdAt;
        this.validUntil = validUntil;
    }

    /** A fresh, active state created at {@code now} and expiring {@code minutes} minutes later. */
    public static State active(long minutes, Instant now) {
        return new State(Status.ACTIVE, now, now.plus(minutes, ChronoUnit.MINUTES));
    }

    /** Mark the item expired (idempotent), stamping {@code expiredAt}. */
    public void expire(Instant at) {
        if (status != Status.EXPIRED) {
            status = Status.EXPIRED;
            expiredAt = at;
        }
    }

    public boolean isActive(Instant now) {
        return !isExpired(now);
    }

    /** The expiry deadline of this item's hold. */
    public Instant validUntil() {
        return validUntil;
    }

    /**
     * Expired if it has been marked {@code EXPIRED}, or {@code now} has reached {@code validUntil} — the
     * deadline itself is already expired, matching the SQL's {@code valid_until > :now} keep-condition
     * (audit I1: the two used to disagree AT the deadline, each reading its own clock).
     */
    public boolean isExpired(Instant now) {
        return status == Status.EXPIRED
            || (validUntil != null && !now.isBefore(validUntil));
    }
}
