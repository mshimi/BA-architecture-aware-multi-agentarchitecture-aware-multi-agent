package com.example.demo.cart.internal.cart.domain;

import com.example.demo.cart.internal.shared.OwnerType;
import java.time.Instant;
import java.util.UUID;

/**
 * The cart sub-domain's named events — what happened to a {@link CartItem}, for logging / observability of the
 * domain flow. Raised by the {@link CartItem} aggregate itself (via {@code registerEvent}) and published when the
 * item is saved, so no use case publishes them. Internal to the booking module (no other module consumes them);
 * sealed so a listener can switch exhaustively, each variant stamping when it occurred.
 */
public sealed interface CartEvent {

    /** When the event occurred. */
    Instant occurredAt();

    /** An item was added to an owner's cart. */
    record ItemAdded(UUID cartItemId, UUID ownerId, OwnerType ownerType, Instant occurredAt) implements CartEvent {

        public ItemAdded(UUID cartItemId, UUID ownerId, OwnerType ownerType) {
            this(cartItemId, ownerId, ownerType, Instant.now());
        }
    }

    /** An item was re-owned from a guest cart onto a customer account at sign-in (the guest → customer merge). */
    record ItemReassigned(UUID cartItemId, UUID fromOwnerId, UUID toUserId, Instant occurredAt) implements CartEvent {

        public ItemReassigned(UUID cartItemId, UUID fromOwnerId, UUID toUserId) {
            this(cartItemId, fromOwnerId, toUserId, Instant.now());
        }
    }

    /** An item was removed from an owner's cart — consumed by the order listener (expires holding orders, cancels their Stripe sessions) and the domain flow log. */
    record ItemRemoved(UUID cartItemId, UUID ownerId, Instant occurredAt) implements CartEvent {

        public ItemRemoved(UUID cartItemId, UUID ownerId) {
            this(cartItemId, ownerId, Instant.now());
        }
    }
}
