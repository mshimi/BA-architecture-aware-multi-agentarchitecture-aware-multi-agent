package com.example.demo.getyourguide.internal.domain.reservation;

import com.example.demo.getyourguide.internal.domain.product.pricing.RetailQuote;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.getyourguide.internal.domain.shared.OptionSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.getyourguide.internal.domain.shared.SelectedDeparture;
import java.time.Instant;
import java.util.UUID;

/**
 * Aggregate root for an expiring channel reservation and its promised configuration.
 * Persistence state access is available; business construction and transitions remain deferred.
 */
public class GygReservation {

    private UUID id;

    private long version = -1;

    private ChannelEnvironment environment;

    private SupplierReservationReference reference;

    private GygReferences gygReferences;

    private OptionSnapshot option;

    private SelectedDeparture departure;

    private ParticipantConfiguration participants;

    private RetailQuote quote;

    private UUID inventoryClaimId;

    private Instant createdAt;

    private Instant expiresAt;

    private ReservationState state;

    protected GygReservation() {
    }
    public static GygReservation hold(UUID id,ChannelEnvironment environment,SupplierReservationReference reference,
        GygReferences remote,OptionSnapshot option,SelectedDeparture departure,ParticipantConfiguration participants,
        RetailQuote quote,UUID claimId,Instant now,Instant expiresAt) {
        if(!expiresAt.isAfter(now)) throw new IllegalArgumentException("Hold expiry must be in the future");
        return restore(new State(id,environment,reference,remote,option,departure,participants,quote,claimId,now,expiresAt,ReservationState.HELD),-1);
    }
    public void consume(Instant now) {
        if(state!=ReservationState.HELD || !expiresAt.isAfter(now)) throw new IllegalStateException("Reservation expired or no longer held");
        state=ReservationState.CONSUMED;
    }
    public void release(Instant now) {
        if(state==ReservationState.CONSUMED) throw new IllegalStateException("A booked reservation must be cancelled through its booking");
        if(state==ReservationState.HELD) state=expiresAt.isAfter(now)?ReservationState.RELEASED:ReservationState.EXPIRED;
    }
    public void expire(Instant now) { if(state==ReservationState.HELD && !expiresAt.isAfter(now)) state=ReservationState.EXPIRED; }
    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, environment, reference, gygReferences, option, departure, participants, quote, inventoryClaimId, createdAt, expiresAt, state);
    }

    /** Reconstitutes stored state without running business transitions. Version -1 denotes an unsaved aggregate. */
    public static GygReservation restore(State state, long version) {
        if (version < -1) throw new IllegalArgumentException("Version must be -1 or nonnegative");
        GygReservation aggregate = new GygReservation();
        aggregate.id = state.id();
        aggregate.environment = state.environment();
        aggregate.reference = state.reference();
        aggregate.gygReferences = state.gygReferences();
        aggregate.option = state.option();
        aggregate.departure = state.departure();
        aggregate.participants = state.participants();
        aggregate.quote = state.quote();
        aggregate.inventoryClaimId = state.inventoryClaimId();
        aggregate.createdAt = state.createdAt();
        aggregate.expiresAt = state.expiresAt();
        aggregate.state = state.state();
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
            SupplierReservationReference reference,
            GygReferences gygReferences,
            OptionSnapshot option,
            SelectedDeparture departure,
            ParticipantConfiguration participants,
            RetailQuote quote,
            UUID inventoryClaimId,
            Instant createdAt,
            Instant expiresAt,
            ReservationState state) {
    }
}

