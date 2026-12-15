package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class LiveSourceSeatAvailabilityGatewayTest {
    final Instant now=Instant.parse("2026-09-14T10:00:00Z");final LocalDate date=LocalDate.of(2026,9,15);
    LiveSourceSeatAvailabilityGateway.Slot slot(int per,int pooled,boolean stop){return new LiveSourceSeatAvailabilityGateway.Slot(LocalTime.of(9,0),per,pooled,3,stop);}
    SourceSeatSnapshot map(List<LiveSourceSeatAvailabilityGateway.Slot> slots){
        var day=new LiveSourceSeatAvailabilityGateway.Day(date,slots,5);
        var facts=new LiveSourceSeatAvailabilityGateway.SeatFacts(1,UUID.randomUUID(),"Africa/Cairo",true,now,List.of(day));
        return LiveSourceSeatAvailabilityGateway.map(ChannelEnvironment.PRODUCTION,facts,day,now).snapshot();
    }
    @Test void separateSupplyKeepsOtherCommitmentsAndFreshness(){var s=map(List.of(slot(20,0,false)));assertThat(s.scope()).isEqualTo(SourceSeatSnapshot.Scope.PER_DEPARTURE);assertThat(s.buckets().get("09:00")).isEqualTo(new SourceSeatSnapshot.Seats(20,3));assertThat(s.validUntil()).isEqualTo(now.plusSeconds(1800));assertThat(s.blockedReason(now)).isNull();}
    @Test void pooledSupplySubtractsTheDayCommitments(){var s=map(List.of(slot(0,20,false)));assertThat(s.scope()).isEqualTo(SourceSeatSnapshot.Scope.DAY_POOL);assertThat(s.buckets().get("DAY")).isEqualTo(new SourceSeatSnapshot.Seats(20,5));}
    @Test void mixedSupplyIsRejected(){assertThat(map(List.of(slot(10,20,false)))).isNull();}
    @Test void stopSaleClosesSupply(){var s=map(List.of(slot(20,0,true)));assertThat(s.buckets().get("09:00").capacity()).isZero();assertThat(s.open()).isFalse();}
    @Test void aStoppedPooledStartDoesNotCloseItsSibling(){var s=map(List.of(slot(0,20,true),new LiveSourceSeatAvailabilityGateway.Slot(LocalTime.NOON,0,20,0,false)));assertThat(s.startTimes()).containsExactly(LocalTime.NOON);assertThat(s.buckets().get("DAY").capacity()).isEqualTo(20);}
}
