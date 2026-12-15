package com.example.demo.getyourguide.internal.domain.booking;

import com.example.demo.getyourguide.internal.domain.product.pricing.RetailQuote;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.getyourguide.internal.domain.shared.OptionSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.getyourguide.internal.domain.shared.SelectedDeparture;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Aggregate root for a confirmed channel commitment. Sold option and departure values are snapshots.
 * Persistence state access is available; business construction and transitions remain deferred.
 */
public class GygBooking {

    private UUID id;

    private long version = -1;

    private ChannelEnvironment environment;

    private SupplierBookingReference reference;

    private UUID reservationId;

    private SupplierReservationReference reservationReference;

    private GygReferences gygReferences;

    private OptionSnapshot option;

    private SelectedDeparture departure;

    private ParticipantConfiguration participants;

    private RetailQuote acceptedPrice;

    private UUID inventoryClaimId;

    private List<Traveler> travelers = new ArrayList<>();

    private PickupDetails pickup;

    private List<Ticket> tickets = new ArrayList<>();

    private BookingState state;

    private Instant confirmedAt;

    private Instant cancelledAt;

    private String cancellationReason;
    private SuppliedRetailPrice suppliedPrice;

    protected GygBooking() {
    }
    public static GygBooking confirm(UUID id,SupplierBookingReference reference,
        com.example.demo.getyourguide.internal.domain.reservation.GygReservation.State reservation,
        java.util.List<Traveler> travelers,PickupDetails pickup,java.util.List<Ticket> tickets,Instant now) {
        return confirm(id,reference,reservation,travelers,pickup,tickets,now,null);
    }
    /** The supplied price is what the channel charged; it is recorded, never used to reject the confirmation. */
    public static GygBooking confirm(UUID id,SupplierBookingReference reference,
        com.example.demo.getyourguide.internal.domain.reservation.GygReservation.State reservation,
        java.util.List<Traveler> travelers,PickupDetails pickup,java.util.List<Ticket> tickets,Instant now,SuppliedRetailPrice supplied) {
        return restore(new State(id,reservation.environment(),reference,reservation.id(),reservation.reference(),reservation.gygReferences(),
            reservation.option(),reservation.departure(),reservation.participants(),reservation.quote(),reservation.inventoryClaimId(),
            travelers,pickup,tickets,BookingState.CONFIRMED,now,null,null,supplied),-1);
    }
    public void cancel(String reason,Instant now) {
        if(state==BookingState.CANCELLED) return;
        state=BookingState.CANCELLED;cancelledAt=now;cancellationReason=reason;
    }
    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, environment, reference, reservationId, reservationReference, gygReferences, option, departure, participants, acceptedPrice, inventoryClaimId, travelers, pickup, tickets, state, confirmedAt, cancelledAt, cancellationReason, suppliedPrice);
    }

    /** Reconstitutes stored state without running business transitions. Version -1 denotes an unsaved aggregate. */
    public static GygBooking restore(State state, long version) {
        if (version < -1) throw new IllegalArgumentException("Version must be -1 or nonnegative");
        GygBooking aggregate = new GygBooking();
        aggregate.id = state.id();
        aggregate.environment = state.environment();
        aggregate.reference = state.reference();
        aggregate.reservationId = state.reservationId();
        aggregate.reservationReference = state.reservationReference();
        aggregate.gygReferences = state.gygReferences();
        aggregate.option = state.option();
        aggregate.departure = state.departure();
        aggregate.participants = state.participants();
        aggregate.acceptedPrice = state.acceptedPrice();
        aggregate.inventoryClaimId = state.inventoryClaimId();
        aggregate.travelers = new ArrayList<>(state.travelers());
        aggregate.pickup = state.pickup();
        aggregate.tickets = new ArrayList<>(state.tickets());
        aggregate.state = state.state();
        aggregate.confirmedAt = state.confirmedAt();
        aggregate.cancelledAt = state.cancelledAt();
        aggregate.cancellationReason = state.cancellationReason();
        aggregate.suppliedPrice = state.suppliedPrice();
        aggregate.version = version;
        return aggregate;
    }

    /** Persistence version; use the instance returned by repository.save for subsequent writes. */
    public long version() {
        return version;
    }

    /** Data required to reconstruct the complete aggregate; not a business creation command. */
    public record State(
            UUID id,
            ChannelEnvironment environment,
            SupplierBookingReference reference,
            UUID reservationId,
            SupplierReservationReference reservationReference,
            GygReferences gygReferences,
            OptionSnapshot option,
            SelectedDeparture departure,
            ParticipantConfiguration participants,
            RetailQuote acceptedPrice,
            UUID inventoryClaimId,
            List<Traveler> travelers,
            PickupDetails pickup,
            List<Ticket> tickets,
            BookingState state,
            Instant confirmedAt,
            Instant cancelledAt,
            String cancellationReason,
            SuppliedRetailPrice suppliedPrice) {
        public State {
            travelers = List.copyOf(travelers);
            tickets = List.copyOf(tickets);
        }
        /** Snapshots written before the supplied price was recorded. */
        public State(UUID id, ChannelEnvironment environment, SupplierBookingReference reference, UUID reservationId,
                     SupplierReservationReference reservationReference, GygReferences gygReferences, OptionSnapshot option,
                     SelectedDeparture departure, ParticipantConfiguration participants, RetailQuote acceptedPrice, UUID inventoryClaimId,
                     List<Traveler> travelers, PickupDetails pickup, List<Ticket> tickets, BookingState state, Instant confirmedAt,
                     Instant cancelledAt, String cancellationReason) {
            this(id, environment, reference, reservationId, reservationReference, gygReferences, option, departure, participants,
                 acceptedPrice, inventoryClaimId, travelers, pickup, tickets, state, confirmedAt, cancelledAt, cancellationReason, null);
        }
    }
}

