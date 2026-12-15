package com.example.demo.fulfilment.internal.domain.transfer;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/**
 * The priced route a ride was bought from, and the company driving it. The supplier is here rather than on the
 * booking: each ride of a round trip can be a different firm.
 */
@Embeddable
public class RouteRef {

    /** The transfer trip in the catalog this ride was priced from, kept for tracing. */
    @Column(name = "route_trip_id")
    private UUID routeId;

    /** The company driving it. */
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** The driving company — public so the admin read side can name who is being paid. */
    public UUID supplierId() {
        return supplierId;
    }

    /** The catalog route — for the completion event; the review module keys a ride's points off it. */
    public UUID routeId() {
        return routeId;
    }

    public static RouteRef of(UUID routeId, UUID supplierId) {
        RouteRef ref = new RouteRef();
        ref.routeId = routeId;
        ref.supplierId = supplierId;
        return ref;
    }
}
