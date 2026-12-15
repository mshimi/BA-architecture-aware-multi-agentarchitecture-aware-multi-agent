package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.reservation.ReservationState;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.shared.domain.Result;

/**
 * UC-13 - Release a still-live reservation and its inventory claim once.
 *
 * <p>Validate environment and upstream ownership references, then change reservation and
 * inventory together under consistent locks. Repeated/expired releases must not change
 * capacity twice. Never treat a consumed reservation as a cancellable booking. Preserve
 * the previous and resulting state so the adapter can apply endpoint-specific repeat
 * and expiry semantics rather than assuming all retries have the same wire response.
 *
 * <p>Implemented by ReleaseOptionReservation for the standard supplier endpoint.
 * Unknown references are reported as NOT_FOUND; the adapter acknowledges them as a no-op.
 * See the module's docs/use-cases.md, UC-13.
 */
public interface ReleaseReservationUseCase {

    Result<Response, Failure> execute(Command command);

    /** Remote references must belong to the saved reservation. The supplier product ID is an
     * optional additional check for internal callers; GYG's cancellation body does not send it. */
    record Command(ChannelEnvironment environment, SupplierReservationReference reservationReference,
                   SupplierProductId supplierProductId, GygReferences gygReferences) {
        public Command(ChannelEnvironment environment, SupplierReservationReference reference, GygReferences remote) {
            this(environment,reference,null,remote);
        }
    }

    /** State transition evidence for protocol-specific response mapping. */
    record Response(SupplierReservationReference reference, ReservationState previousState,
                    ReservationState state) {}
}
