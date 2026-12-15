package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.ports.SourceSeatAvailabilityGateway;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;
class RefreshSourceSeatsFlowTest {
    SavedReservationFlowTest f;SourceSeatAvailabilityGateway gateway;GygInventoryJobs jobs;JdbcTemplate jdbc;
    @BeforeAll static void database(){SavedReservationFlowTest.database();}
    @AfterAll static void close(){SavedReservationFlowTest.close();}
    @BeforeEach void setup(){f=new SavedReservationFlowTest();f.setup();gateway=mock(SourceSeatAvailabilityGateway.class);jdbc=new JdbcTemplate(ds);jdbc.update("delete from gyg_inventory_changes");jobs=new GygInventoryJobs(f.pools,f.products,f.days,gateway,f.journal,mock(PrepareSharedAvailability.class),f.clock,f.manager,365,200);}
    SourceSeatSnapshot source(long revision,Instant observed,int capacity){return new SourceSeatSnapshot(ENV,f.source,DATE,ZoneId.of("Africa/Cairo"),SourceSeatSnapshot.Scope.DAY_POOL,revision,observed,observed.plusSeconds(3600),SourceSeatSnapshot.Origin.FAKE,true,List.of(AM,PM),Map.of("DAY",new SourceSeatSnapshot.Seats(capacity,0)));}
    void poll(SourceSeatSnapshot snapshot){when(gateway.fetchRange(eq(ENV),eq(f.source),any(),any())).thenReturn(Map.of(DATE,new SourceSeatAvailabilityGateway.Outcome(snapshot,null)));jobs.refresh(0,14);}
    @Test void unchangedContentRenewsFreshnessWithoutChangeEvent(){
        f.tx.executeWithoutResult(s->{var day=f.days.findById(f.dayId()).orElseThrow();day.apply(source(2,NOW.minusSeconds(3500),20),f.source);f.days.save(day);});
        poll(source(3,NOW,20));var saved=f.days.findById(f.dayId()).orElseThrow().snapshot().source();assertThat(saved.observedAt()).isEqualTo(NOW);assertThat(saved.revision()).isEqualTo(2);assertThat(jdbc.queryForObject("select count(*) from gyg_inventory_changes",Integer.class)).isZero();
    }
    @Test void changedCapacityRecordsAnEventAndOlderObservationIsIgnored(){poll(source(2,NOW,17));assertThat(f.days.findById(f.dayId()).orElseThrow().snapshot().source().buckets().get("DAY").capacity()).isEqualTo(17);assertThat(jdbc.queryForObject("select count(*) from gyg_inventory_changes",Integer.class)).isEqualTo(1);poll(source(1,NOW.minusSeconds(1),25));assertThat(f.days.findById(f.dayId()).orElseThrow().snapshot().source().revision()).isEqualTo(2);}
    @Test void horizonPrioritizesNearestDatesAndHonorsThePreparationCap(){
        var preparation=mock(PrepareSharedAvailability.class);
        when(preparation.prepare(any(),any(),any(),any())).thenReturn(1);
        var listed=mock(GygInventoryPoolRepository.class);
        when(listed.findAll(eq(ENV),isNull(),anyInt())).thenReturn(List.of(f.pool));
        var bounded=new GygInventoryJobs(listed,f.products,f.days,gateway,f.journal,preparation,f.clock,f.manager,365,2);
        bounded.prepare();
        var dates=org.mockito.ArgumentCaptor.forClass(LocalDate.class);
        verify(preparation,times(2)).prepare(eq(ENV),eq(f.pool.snapshot().id()),dates.capture(),any());
        assertThat(dates.getAllValues()).containsExactly(NOW.atZone(ZoneOffset.UTC).toLocalDate(),NOW.atZone(ZoneOffset.UTC).toLocalDate().plusDays(1));
    }
    @Test void alreadyFreshDatesDoNotConsumePreparationBudgetButFailuresDo(){
        var preparation=mock(PrepareSharedAvailability.class);
        when(preparation.prepare(any(),any(),any(),any())).thenReturn(0).thenThrow(new IllegalArgumentException("source unavailable"));
        var listed=mock(GygInventoryPoolRepository.class);
        when(listed.findAll(eq(ENV),isNull(),anyInt())).thenReturn(List.of(f.pool));
        var bounded=new GygInventoryJobs(listed,f.products,f.days,gateway,f.journal,preparation,f.clock,f.manager,365,2);
        bounded.prepare();verify(preparation,times(3)).prepare(any(),any(),any(),any());
    }
    @Test void aNearTermObservationCanShortenPreviouslyFarTermFreshness(){
        var day=f.days.findById(f.dayId()).orElseThrow();
        var old=source(2,NOW.minusSeconds(1),20);
        var far=new SourceSeatSnapshot(ENV,f.source,DATE,old.zone(),old.scope(),2,old.observedAt(),NOW.plus(Duration.ofHours(12)),old.origin(),true,old.startTimes(),old.buckets());
        day.apply(far,f.source);
        var near=new SourceSeatSnapshot(ENV,f.source,DATE,old.zone(),old.scope(),3,NOW,NOW.plus(Duration.ofMinutes(30)),old.origin(),true,old.startTimes(),old.buckets());
        assertThat(day.refreshFreshness(near)).isTrue();
        assertThat(day.snapshot().source().validUntil()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(day.snapshot().source().revision()).isEqualTo(2);
    }
}
