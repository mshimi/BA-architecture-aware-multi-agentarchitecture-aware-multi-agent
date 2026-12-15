package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Complete persistent local Sandbox flow for fixed private packages. All resource mutations lock the
 * pool before product/day/reservation/booking rows. Live coordination is deliberately unavailable. */
@Service
public class PrivateSandboxBookingHandler implements ReserveDepartureUseCase,ConfirmBookingUseCase,
    ReleaseReservationUseCase,CancelBookingUseCase,QueryAvailabilityUseCase {
    private final GygProductRepository products;private final GygInventoryPoolRepository pools;private final GygInventoryDayRepository days;
    private final GygReservationRepository reservations;private final GygBookingRepository bookings;
    private final PreparedPrivateDepartureRepository offers;private final GygConfigurationRepository settings;
    private final SharedSeatClaimsUseCase claims;private final InventoryCommandJournal journal;private final Clock clock;private final TransactionTemplate tx;
    public PrivateSandboxBookingHandler(GygProductRepository products,GygInventoryPoolRepository pools,GygInventoryDayRepository days,
        GygReservationRepository reservations,GygBookingRepository bookings,PreparedPrivateDepartureRepository offers,
        GygConfigurationRepository settings,SharedSeatClaimsUseCase claims,InventoryCommandJournal journal,Clock clock,PlatformTransactionManager manager) {
        this.products=products;this.pools=pools;this.days=days;this.reservations=reservations;this.bookings=bookings;this.offers=offers;
        this.settings=settings;this.claims=claims;this.journal=journal;this.clock=clock;tx=new TransactionTemplate(manager);
    }
    public static final class Rejected extends RuntimeException { public final FailureKind kind;Rejected(FailureKind k,String message){super(message);kind=k;} }
    private static void require(boolean valid,FailureKind kind,String message) { if(!valid)throw new Rejected(kind,message); }
    private static void sandbox(ChannelEnvironment env) { require(env==ChannelEnvironment.SANDBOX,FailureKind.FORBIDDEN,"Only prepared Sandbox offers are supported"); }
    private <T> Result<T,Failure> transact(Supplier<T> work) {
        try { return Result.success(tx.execute(status->work.get())); }
        catch(Rejected rejected) { return Result.failure(new Failure(rejected.kind,rejected.getMessage(),List.of())); }
        catch(IllegalArgumentException rejected) { return Result.failure(new Failure(FailureKind.INVALID_INPUT,Objects.toString(rejected.getMessage(),"Invalid request"),List.of())); }
        catch(IllegalStateException rejected) { return Result.failure(new Failure(FailureKind.INVALID_STATE,Objects.toString(rejected.getMessage(),"Invalid state"),List.of())); }
    }
    public record Resolved(GygProduct product,GygOption.State option) {}
    public Resolved resolve(ChannelEnvironment env,SupplierProductId id) {
        sandbox(env);var p=products.findBySupplierProductId(env,id).orElseThrow(()->new Rejected(FailureKind.NOT_FOUND,"Unknown product"));
        var o=p.snapshot().options().stream().filter(x->x.supplierProductId().equals(id)).findFirst().orElseThrow();
        require(o.mapping().privatePackage()!=null,FailureKind.NOT_READY,"Configure an explicit private package");return new Resolved(p,o);
    }
    private Resolved locked(ChannelEnvironment env,SupplierProductId id) {
        var found=resolve(env,id);UUID pool=found.option().configuration().inventory().poolId();pools.lock(env,pool);
        var p=products.findByIdForUpdate(env,found.product().snapshot().id()).orElseThrow();
        return new Resolved(p,p.snapshot().options().stream().filter(o->o.supplierProductId().equals(id)).findFirst().orElseThrow());
    }
    private static Instant instant(Departure d) { return OffsetDateTime.of(d.date(),d.startTime(),d.offset()).toInstant(); }
    private void participants(ParticipantConfiguration party,GygOption.State option) {
        require(party!=null && party.lines().size()==1,FailureKind.INVALID_INPUT,"Use exactly one GROUP item");
        var line=party.lines().getFirst();require(line!=null && line.category()==TicketCategory.GROUP && line.count()==1 && line.groupSize()!=null
            && line.groupSize()>=1 && line.groupSize()<=option.mapping().privatePackage().maximumParticipants(),FailureKind.INVALID_INPUT,"One group with 1–"+option.mapping().privatePackage().maximumParticipants()+" participants is required");
    }
    private void remote(GygReferences refs) { require(refs!=null && refs.bookingReference()!=null && !refs.bookingReference().isBlank() && refs.bookingReference().length()<=200,FailureKind.INVALID_INPUT,"GYG booking reference required"); }
    private boolean ready(Resolved found,PreparedPrivateDeparture offer) {
        var config=settings.find(ChannelEnvironment.SANDBOX);var o=found.option();
        return SalesReadiness.lifecycle(ChannelEnvironment.SANDBOX,found.product().snapshot().state(),o.state())
            && o.configuration().attendance()!=null && o.configurationRevision()==offer.optionRevision()
            && config.isPresent() && config.get().version()==offer.configurationVersion()
            && offer.validUntil().isAfter(clock.instant()) && config.get().acceptsNewBooking(offer.start(),clock.instant());
    }
    private int available(Resolved found,PreparedPrivateDeparture offer) {
        if(!ready(found,offer))return 0;
        var o=found.option();var id=new InventoryDayId(ChannelEnvironment.SANDBOX,o.configuration().inventory().poolId(),offer.departure().date());
        var pool=pools.find(id.environment(),id.poolId());var day=days.findById(id);
        if(pool.isEmpty()||day.isEmpty()||day.get().snapshot().source()==null)return 0;
        var s=day.get().snapshot().source();
        if(s.unit()!=CapacityUnit.GROUP || s.participantsPerUnit()<o.mapping().privatePackage().maximumParticipants() || !s.startTimes().contains(offer.departure().startTime()))return 0;
        return day.get().available(day.get().bucket(offer.departure().startTime()),pool.get().snapshot().limit(),pool.get().snapshot().paused(),clock.instant());
    }
    /** Portal setup reference only; get-availabilities remains authoritative for each departure price. */
    public com.example.demo.shared.domain.money.Money referencePrice(SupplierProductId productId) {
        var found=resolve(ChannelEnvironment.SANDBOX,productId);
        return offers.find(ChannelEnvironment.SANDBOX,productId,clock.instant(),clock.instant().plus(Duration.ofDays(400))).stream()
            .filter(offer->ready(found,offer)).min(Comparator.comparing(offer->offer.start().toInstant()))
            .map(PreparedPrivateDeparture::sellingPrice).orElseThrow(()->new Rejected(FailureKind.NOT_READY,"Prepare a future Sandbox departure before retrieving its pricing categories"));
    }
    public Result<QueryAvailabilityUseCase.Response,Failure> execute(QueryAvailabilityUseCase.Query q) {
        return transact(()->{
            var found=resolve(q.environment(),q.supplierProductId());
            require(!q.toInclusive().isBefore(q.fromInclusive()) && Duration.between(q.fromInclusive(),q.toInclusive()).compareTo(Duration.ofDays(400))<=0,FailureKind.INVALID_INPUT,"Choose an ordered interval up to 400 days");
            var config=settings.find(q.environment());
            var lines=offers.find(q.environment(),q.supplierProductId(),q.fromInclusive().toInstant(),q.toInclusive().toInstant()).stream().map(offer->{
                int count=available(found,offer);
                return new OccurrenceView(offer.departure(),Optional.of(selected(found.option(),offer)),count>0,List.of(),
                    config.map(c->Duration.ofHours(c.minimumLeadHours())),List.of(new CategoryRetailPrice(TicketCategory.GROUP,offer.sellingPrice(),null)),Optional.of(CapacityUnit.GROUP),Optional.of(count),Optional.empty());
            }).toList();return new QueryAvailabilityUseCase.Response(q.supplierProductId(),lines);
        });
    }
    private SelectedDeparture selected(GygOption.State o,PreparedPrivateDeparture offer) {
        var id=new InventoryDayId(offer.environment(),o.configuration().inventory().poolId(),offer.departure().date());
        return new SelectedDeparture(offer.departure(),new SourceDepartureReference(o.mapping().excursionId(),offer.departure()),new InventoryBucketReference.DepartureBucket(id,offer.departure().startTime()));
    }
    public Result<ReservationView,Failure> execute(ReserveDepartureUseCase.Command c) {
        return transact(()->{
            sandbox(c.environment());remote(c.gygReferences());var found=locked(c.environment(),c.supplierProductId());participants(c.participants(),found.option());
            var utc=instant(c.departure()).atOffset(ZoneOffset.UTC);
            var canonical=new ReserveDepartureUseCase.Command(c.environment(),c.supplierProductId(),new Departure(utc.toLocalDate(),utc.toLocalTime(),ZoneOffset.UTC,ZoneOffset.UTC),c.participants(),c.gygReferences());
            String key="private-reserve-"+digest(canonical.toString());
            var view=journal.execute(c.environment(),key,canonical,ReservationView.class,()->{
                var offer=offers.find(c.environment(),c.supplierProductId(),instant(c.departure())).orElseThrow(()->new Rejected(FailureKind.UNSUPPORTED_DEPARTURE,"Departure has not been prepared"));
                require(ready(found,offer),FailureKind.NOT_READY,"Reprepare the Sandbox offer after settings changes or expiry");
                require(available(found,offer)>=1,FailureKind.INSUFFICIENT_CAPACITY,"No private resource remains");
                UUID id=UUID.randomUUID();Instant now=clock.instant(),expiry=now.plus(Duration.ofHours(1));var o=found.option();var selected=selected(o,offer);
                var dayId=((InventoryBucketReference.DepartureBucket)selected.inventoryBucket()).inventoryDayId();
                var claim=claims.hold(dayId,id,offer.departure().startTime(),1,expiry);
                var line=c.participants().lines().getFirst();var quote=new RetailQuote(offer.sellingPrice().currency(),List.of(new PricedParticipantLine(TicketCategory.GROUP,1,line.groupSize(),offer.sellingPrice(),offer.sellingPrice())),offer.sellingPrice(),now);
                var reservation=GygReservation.hold(id,c.environment(),new SupplierReservationReference(SupplierReferences.reservation()),c.gygReferences(),
                    new OptionSnapshot(found.product().snapshot().id(),o.id(),o.supplierProductId(),o.configurationRevision(),o.mapping(),o.configuration()),selected,c.participants(),quote,claim,now,expiry);
                return reservationView(reservations.save(reservation));
            });
            var saved=reservations.findById(c.environment(),view.id()).orElseThrow();
            require(saved.snapshot().state()==ReservationState.HELD && saved.snapshot().expiresAt().isAfter(clock.instant()),FailureKind.RESERVATION_EXPIRED,"Reservation was already consumed, released or expired");
            return reservationView(saved);
        });
    }
    private GygReservation lockReservation(ChannelEnvironment env,SupplierReservationReference ref) {
        sandbox(env);var initial=reservations.findByReference(env,ref).orElseThrow(()->new Rejected(FailureKind.NOT_FOUND,"Unknown reservation"));
        pools.lock(env,initial.snapshot().option().configuration().inventory().poolId());return reservations.findByIdForUpdate(env,initial.snapshot().id()).orElseThrow();
    }
    private InventoryDayId day(GygReservation.State r) { return new InventoryDayId(r.environment(),r.option().configuration().inventory().poolId(),r.departure().advertisedDeparture().date()); }
    private void ownership(GygReservation.State r,SupplierProductId product,GygReferences refs) {
        remote(refs);require(r.option().supplierProductId().equals(product) && r.gygReferences().bookingReference().equals(refs.bookingReference()),FailureKind.REFERENCE_MISMATCH,"Product and GYG reference must match the reservation");
    }
    public Result<BookingView,Failure> execute(ConfirmBookingUseCase.Command c) {
        return transact(()->{
            var reservation=lockReservation(c.environment(),c.reservationReference());var r=reservation.snapshot();ownership(r,c.supplierProductId(),c.gygReferences());
            require(instant(r.departure().advertisedDeparture()).equals(instant(c.departure())) && r.participants().equals(c.participants()),FailureKind.REFERENCE_MISMATCH,"Departure and party must match the hold");
            require(c.suppliedRetailPrice()!=null,FailureKind.INVALID_INPUT,"Currency and retail prices are required");
            var supplied=c.suppliedRetailPrice().differsFrom(r.quote())?c.suppliedRetailPrice().deviating():c.suppliedRetailPrice();
            var previous=bookings.findByReservationId(c.environment(),r.id());
            if(previous.isPresent()) { require(previous.get().snapshot().state()==BookingState.CONFIRMED,FailureKind.INVALID_STATE,"Booking was cancelled");return bookingView(previous.get()); }
            require(r.state()==ReservationState.HELD && r.expiresAt().isAfter(clock.instant()),FailureKind.RESERVATION_EXPIRED,"Reservation expired or no longer held");
            var booking=GygBooking.confirm(UUID.randomUUID(),new SupplierBookingReference(SupplierReferences.booking()),r,
                c.travelers()==null?List.of():c.travelers(),c.pickup().orElse(null),List.of(new Ticket(TicketCategory.GROUP,SupplierReferences.ticket(),TicketCodeType.QR_CODE,null)),clock.instant(),supplied);
            claims.confirm(day(r),r.inventoryClaimId(),booking.snapshot().id());reservation.consume(clock.instant());reservations.save(reservation);
            return bookingView(bookings.save(booking));
        });
    }
    public Result<ReleaseReservationUseCase.Response,Failure> execute(ReleaseReservationUseCase.Command c) {
        return transact(()->{
            var reservation=lockReservation(c.environment(),c.reservationReference());var r=reservation.snapshot();ownership(r,c.supplierProductId(),c.gygReferences());
            require(r.state()!=ReservationState.CONSUMED,FailureKind.INVALID_STATE,"Cancel the booking instead of its consumed hold");
            reservation.release(clock.instant());claims.release(day(r),r.inventoryClaimId());reservations.save(reservation);
            return new ReleaseReservationUseCase.Response(r.reference(),r.state(),reservation.snapshot().state());
        });
    }
    public Result<CancelBookingUseCase.Response,Failure> execute(CancelBookingUseCase.Command c) {
        return transact(()->{
            sandbox(c.environment());var initial=bookings.findByReference(c.environment(),c.bookingReference()).orElseThrow(()->new Rejected(FailureKind.NOT_FOUND,"Unknown booking"));
            pools.lock(c.environment(),initial.snapshot().option().configuration().inventory().poolId());
            var booking=bookings.findByIdForUpdate(c.environment(),initial.snapshot().id()).orElseThrow();var b=booking.snapshot();remote(c.gygReferences());
            require(b.option().supplierProductId().equals(c.supplierProductId())&&b.gygReferences().bookingReference().equals(c.gygReferences().bookingReference()),FailureKind.REFERENCE_MISMATCH,"Booking ownership mismatch");
            if(b.state()!=BookingState.CANCELLED) {
                var id=new InventoryDayId(c.environment(),b.option().configuration().inventory().poolId(),b.departure().advertisedDeparture().date());
                claims.release(id,b.inventoryClaimId());booking.cancel(c.reason().orElse(null),clock.instant());bookings.save(booking);
            }
            return new CancelBookingUseCase.Response(b.reference(),b.state(),booking.snapshot().state());
        });
    }
    private static String digest(String text) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private ReservationView reservationView(GygReservation r) {var s=r.snapshot();return new ReservationView(s.id(),r.version(),s.environment(),s.reference(),s.gygReferences(),s.option(),s.departure(),s.participants(),s.quote(),s.state(),s.createdAt(),s.expiresAt());}
    private BookingView bookingView(GygBooking b) {var s=b.snapshot();return new BookingView(s.id(),b.version(),s.environment(),s.reference(),s.reservationReference(),s.gygReferences(),s.option(),s.departure(),s.participants(),s.acceptedPrice(),s.travelers(),Optional.ofNullable(s.pickup()),s.tickets(),s.state(),s.confirmedAt(),Optional.ofNullable(s.cancelledAt()));}
}
