package com.example.demo.getyourguide.internal.domain.inventory;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SharedSeatInventoryTest {
    static final UUID SOURCE=UUID.randomUUID();
    static final LocalDate DATE=LocalDate.of(2026,9,20);
    static final Instant NOW=Instant.parse("2026-09-13T08:00:00Z");
    static final LocalTime AM=LocalTime.of(8,0), PM=LocalTime.of(14,0);
    static final GygSeatLimit TEN=new GygSeatLimit(GygSeatLimit.Mode.CAPPED,10);
    static final GygSeatLimit ALL=new GygSeatLimit(GygSeatLimit.Mode.ALL_AVAILABLE,null);
    SourceSeatSnapshot snapshot(long revision,int capacity,int other,SourceSeatSnapshot.Scope scope) {
        var seats=new SourceSeatSnapshot.Seats(capacity,other);
        return new SourceSeatSnapshot(ChannelEnvironment.SANDBOX,SOURCE,DATE,ZoneId.of("Africa/Cairo"),scope,revision,NOW,NOW.plusSeconds(3600),
            SourceSeatSnapshot.Origin.FAKE,true,List.of(AM,PM),scope==SourceSeatSnapshot.Scope.DAY_POOL?Map.of("DAY",seats):Map.of("08:00",seats,"14:00",seats));
    }
    GygInventoryDay day(SourceSeatSnapshot snapshot) {
        var day=GygInventoryDay.create(new InventoryDayId(ChannelEnvironment.SANDBOX,GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,SOURCE),DATE));
        day.apply(snapshot,SOURCE);return day;
    }
    @Test void threeOptionReservationsDrawOneCumulativeChannelLimit() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        day.hold(UUID.randomUUID(),AM,4,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(6);
        day.hold(UUID.randomUUID(),PM,3,NOW.plusSeconds(300),TEN,false,NOW);
        day.hold(UUID.randomUUID(),AM,3,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.available("DAY",TEN,false,NOW)).isZero();
        assertThatThrownBy(()->day.hold(UUID.randomUUID(),AM,1,NOW.plusSeconds(300),TEN,false,NOW)).hasMessageContaining("Insufficient");
    }
    @Test void sourceAvailabilityBoundsBothPoliciesAndReflectsOtherChannels() {
        var day=day(snapshot(1,20,7,SourceSeatSnapshot.Scope.DAY_POOL));
        day.hold(UUID.randomUUID(),AM,4,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.available("DAY",ALL,false,NOW)).isEqualTo(9);
        assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(6);
        day.apply(snapshot(2,20,15,SourceSeatSnapshot.Scope.DAY_POOL),SOURCE);
        assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(1);
    }
    @Test void holdConfirmationRetriesAndCancellationDoNotDoubleCount() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));var reservation=UUID.randomUUID();var booking=UUID.randomUUID();
        var claim=day.hold(reservation,AM,4,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.hold(reservation,AM,4,NOW.plusSeconds(400),TEN,false,NOW)).isEqualTo(claim);
        day.confirm(claim,booking,NOW);day.confirm(claim,booking,NOW);
        assertThat(day.held("DAY",NOW)).isZero();assertThat(day.booked("DAY")).isEqualTo(4);
        assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(6);
        day.release(claim);day.release(claim);assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(10);
        assertThatThrownBy(()->day.hold(reservation,AM,4,NOW.plusSeconds(300),TEN,false,NOW)).hasMessageContaining("released");
    }
    @Test void expiredHoldsCannotBeConfirmedAndAreExcludedWithoutAJob() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        var claim=day.hold(UUID.randomUUID(),AM,10,NOW.plusSeconds(1),TEN,false,NOW);
        assertThat(day.available("DAY",TEN,false,NOW.plusSeconds(1))).isEqualTo(10);
        assertThatThrownBy(()->day.confirm(claim,UUID.randomUUID(),NOW.plusSeconds(1))).hasMessageContaining("no longer held");
        day.expire(NOW.plusSeconds(1));day.expire(NOW.plusSeconds(2));
        assertThat(day.snapshot().claims().getFirst().state()).isEqualTo(ClaimState.EXPIRED);
    }
    @Test void olderDuplicateAndConflictingSnapshotsCannotResetClaims() {
        var source=snapshot(2,20,0,SourceSeatSnapshot.Scope.DAY_POOL);var day=day(source);
        day.hold(UUID.randomUUID(),AM,4,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.apply(source,SOURCE)).isFalse();assertThat(day.apply(snapshot(1,100,0,source.scope()),SOURCE)).isFalse();
        assertThat(day.available("DAY",TEN,false,NOW)).isEqualTo(6);
        day.apply(snapshot(2,21,0,source.scope()),SOURCE);
        assertThat(day.available("DAY",TEN,false,NOW)).isZero();
        assertThat(day.held("DAY",NOW)).isEqualTo(4);
    }
    @Test void capacityReductionClosesSalesWithoutDeletingConfirmedCommitments() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        var claim=day.hold(UUID.randomUUID(),AM,8,NOW.plusSeconds(300),TEN,false,NOW);day.confirm(claim,UUID.randomUUID(),NOW);
        day.apply(snapshot(2,5,0,SourceSeatSnapshot.Scope.DAY_POOL),SOURCE);
        assertThat(day.available("DAY",TEN,false,NOW)).isZero();assertThat(day.booked("DAY")).isEqualTo(8);
    }
    @Test void separateSourceDeparturesStayIndependent() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.PER_DEPARTURE));
        day.hold(UUID.randomUUID(),AM,10,NOW.plusSeconds(300),TEN,false,NOW);
        assertThat(day.available("08:00",TEN,false,NOW)).isZero();assertThat(day.available("14:00",TEN,false,NOW)).isEqualTo(10);
    }
    @Test void unknownStalePausedAndFakeProductionDataCannotSell() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        assertThat(day.available("DAY",ALL,false,NOW.plusSeconds(3600))).isZero();
        assertThat(day.available("DAY",ALL,true,NOW)).isZero();
        day.sourceUnavailable("Source unavailable");assertThat(day.available("DAY",ALL,false,NOW)).isZero();
        var original=snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL);
        var live=new SourceSeatSnapshot(ChannelEnvironment.PRODUCTION,SOURCE,DATE,original.zone(),original.scope(),1,NOW,NOW.plusSeconds(60),SourceSeatSnapshot.Origin.LIVE,true,original.startTimes(),original.buckets());
        assertThat(live.blockedReason(NOW)).isNull();
        assertThat(live.blockedReason(NOW.plusSeconds(60))).isNotNull();
        var fake=new SourceSeatSnapshot(ChannelEnvironment.PRODUCTION,SOURCE,DATE,original.zone(),original.scope(),1,NOW,NOW.plusSeconds(60),SourceSeatSnapshot.Origin.FAKE,true,original.startTimes(),original.buckets());
        assertThat(fake.blockedReason(NOW)).isNotNull();
    }
    @Test void sourceTopologyChangesCloseSalesInsteadOfCopyingSeats() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        day.hold(UUID.randomUUID(),AM,4,NOW.plusSeconds(300),TEN,false,NOW);
        day.apply(snapshot(2,20,0,SourceSeatSnapshot.Scope.PER_DEPARTURE),SOURCE);
        assertThat(day.available("DAY",TEN,false,NOW)).isZero();assertThat(day.held("DAY",NOW)).isEqualTo(4);
        day.apply(snapshot(3,20,0,SourceSeatSnapshot.Scope.PER_DEPARTURE),SOURCE);
        assertThat(day.available("08:00",TEN,false,NOW)).isZero();
    }
    @Test void limitsRejectInflationAndReductionsBelowCommitmentsAndAllowDatedInheritance() {
        var day=day(snapshot(1,20,0,SourceSeatSnapshot.Scope.DAY_POOL));
        assertThatThrownBy(()->day.configureLimit(new GygSeatLimit(GygSeatLimit.Mode.CAPPED,21),ALL,NOW)).hasMessageContaining("exceeds");
        day.hold(UUID.randomUUID(),AM,8,NOW.plusSeconds(300),ALL,false,NOW);
        assertThatThrownBy(()->day.configureLimit(new GygSeatLimit(GygSeatLimit.Mode.CAPPED,7),ALL,NOW)).hasMessageContaining("below");
        day.configureLimit(TEN,ALL,NOW);assertThat(day.available("DAY",ALL,false,NOW)).isEqualTo(2);
        day.configureLimit(null,ALL,NOW);assertThat(day.available("DAY",ALL,false,NOW)).isEqualTo(12);
    }
    @Test void poolIdentityDoesNotDependOnProductsOrOptionsButDoesOnSourceAndEnvironment() {
        assertThat(GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,SOURCE)).isEqualTo(GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,SOURCE));
        assertThat(GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,SOURCE)).isNotEqualTo(GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,UUID.randomUUID()));
        assertThat(GygInventoryPool.canonicalId(ChannelEnvironment.SANDBOX,SOURCE)).isNotEqualTo(GygInventoryPool.canonicalId(ChannelEnvironment.PRODUCTION,SOURCE));
    }
}
