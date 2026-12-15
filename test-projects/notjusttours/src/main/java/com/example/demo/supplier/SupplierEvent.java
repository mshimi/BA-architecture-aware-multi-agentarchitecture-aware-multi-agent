package com.example.demo.supplier;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code Supplier} aggregate, one per kind of change. Sealed so consumers can
 * exhaustively {@code switch}; published automatically when the aggregate is saved (it extends
 * {@code AbstractAggregateRoot} and {@code registerEvent}s these).
 *
 * <p>Payloads are deliberately small (ids / codes only) so they stay within the modulith
 * {@code event_publication} serialized-event column limit.
 *
 * <p>Suspension/deactivation does not need an event-driven session teardown: supplier access is enforced
 * live — the security module's {@code SupplierAccessGate} (implemented here over the status lookup) is
 * consulted at supplier sign-in and on every {@code @CurrentSupplier} resolution, so {@link Suspended} /
 * {@link Deactivated} take effect on the supplier's next request even for tokens already in flight (F5).
 */
public sealed interface SupplierEvent {

    /** The supplier this event is about. */
    UUID supplierId();

    /** When the change occurred. */
    Instant occurredAt();

    /** A new supplier was registered. */
    record Registered(UUID supplierId, SignupFlow signupFlow, Instant occurredAt) implements SupplierEvent {
        public Registered(UUID supplierId, SignupFlow signupFlow) {
            this(supplierId, signupFlow, Instant.now());
        }
    }

    /** An admin validated the supplier (carries who). */
    record Validated(UUID supplierId, String validatedBy, Instant occurredAt) implements SupplierEvent {
        public Validated(UUID supplierId, String validatedBy) {
            this(supplierId, validatedBy, Instant.now());
        }
    }

    /** An admin cleared a supplier's validation. */
    record Invalidated(UUID supplierId, Instant occurredAt) implements SupplierEvent {
        public Invalidated(UUID supplierId) {
            this(supplierId, Instant.now());
        }
    }

    /**
     * The company profile (name, contact data, description) was edited. Consumers holding denormalized
     * supplier fields — e.g. the {@code supplierName} in transfers' live snapshots — must refresh on it;
     * without this event a rename never reached them (F1).
     */
    record ProfileUpdated(UUID supplierId, Instant occurredAt) implements SupplierEvent {
        public ProfileUpdated(UUID supplierId) {
            this(supplierId, Instant.now());
        }
    }

    /** The supplier was switched on (to active), from draft / suspended / deactivated. */
    record Activated(UUID supplierId, Instant occurredAt) implements SupplierEvent {
        public Activated(UUID supplierId) {
            this(supplierId, Instant.now());
        }
    }

    /** An admin put the supplier on hold; carries the reason note. */
    record Suspended(UUID supplierId, String note, Instant occurredAt) implements SupplierEvent {
        public Suspended(UUID supplierId, String note) {
            this(supplierId, note, Instant.now());
        }
    }

    /** An admin switched the supplier off. */
    record Deactivated(UUID supplierId, Instant occurredAt) implements SupplierEvent {
        public Deactivated(UUID supplierId) {
            this(supplierId, Instant.now());
        }
    }

    /** A service was assigned to the supplier. */
    record ServiceAdded(UUID supplierId, ServiceType service, Instant occurredAt) implements SupplierEvent {
        public ServiceAdded(UUID supplierId, ServiceType service) {
            this(supplierId, service, Instant.now());
        }
    }

    /** A service was removed from the supplier. */
    record ServiceRemoved(UUID supplierId, ServiceType service, Instant occurredAt) implements SupplierEvent {
        public ServiceRemoved(UUID supplierId, ServiceType service) {
            this(supplierId, service, Instant.now());
        }
    }

    /** Payout details were assigned (or replaced) for a currency. */
    record PayoutAssigned(UUID supplierId, String currencyCode, Instant occurredAt) implements SupplierEvent {
        public PayoutAssigned(UUID supplierId, String currencyCode) {
            this(supplierId, currencyCode, Instant.now());
        }
    }

    /** Payout details were removed for a currency. */
    record PayoutUnassigned(UUID supplierId, String currencyCode, Instant occurredAt) implements SupplierEvent {
        public PayoutUnassigned(UUID supplierId, String currencyCode) {
            this(supplierId, currencyCode, Instant.now());
        }
    }
}
