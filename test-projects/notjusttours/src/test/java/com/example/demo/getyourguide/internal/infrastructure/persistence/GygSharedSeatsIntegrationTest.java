package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.usecases.SharedSeatClaimsHandler;
import com.example.demo.getyourguide.internal.application.usecases.InventoryAdminHandler;
import com.example.demo.getyourguide.internal.application.usecases.InventoryAdminUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract;
import com.example.demo.getyourguide.internal.application.ports.SourceSeatAvailabilityGateway;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;

class GygSharedSeatsIntegrationTest {
    static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:17-alpine");
    static DriverManagerDataSource ds;
    static final Instant NOW=Instant.parse("2026-09-13T08:00:00Z");
    @BeforeAll static void database() {
        DB.start();ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V26__getyourguide_domain_repositories.sql"),new ClassPathResource("db/migration/V28__gyg_shared_seat_pools.sql")).execute(ds);
    }
    @AfterAll static void close() { DB.stop(); }
    @Test void lastSeatsRaceIsSerializedAcrossDifferentReservationsAndSurvivesReload() throws Exception {
        var store=new JdbcAggregateStore(ds);var pools=new GygInventoryPoolRepositoryAdapter(store);var days=new GygInventoryDayRepositoryAdapter(store);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var source=UUID.randomUUID();var env=ChannelEnvironment.SANDBOX;var date=LocalDate.of(2026,9,20);var time=LocalTime.of(8,0);
        var pool=GygInventoryPool.create(env,source,"Cairo shared",UUID.randomUUID(),NOW);
        pool.configure("Cairo shared",new GygSeatLimit(GygSeatLimit.Mode.CAPPED,10),false,UUID.randomUUID(),NOW);
        var id=new InventoryDayId(env,pool.snapshot().id(),date);var day=GygInventoryDay.create(id);
        day.apply(new SourceSeatSnapshot(env,source,date,ZoneOffset.UTC,SourceSeatSnapshot.Scope.DAY_POOL,1,NOW,NOW.plusSeconds(600),SourceSeatSnapshot.Origin.FAKE,true,List.of(time),Map.of("DAY",new SourceSeatSnapshot.Seats(20,0))),source);
        tx.executeWithoutResult(status->{pools.save(pool);days.save(day);});
        var journal=new JdbcInventoryJournal(store);var handler=new SharedSeatClaimsHandler(pools,days,journal,Clock.fixed(NOW,ZoneOffset.UTC));
        var gate=new CountDownLatch(1);
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            var jobs=new ArrayList<Future<Boolean>>();
            for(int i=0;i<3;i++) jobs.add(executor.submit(()->{gate.await();try { tx.executeWithoutResult(status->handler.hold(id,UUID.randomUUID(),time,6,NOW.plusSeconds(60)));return true; } catch(IllegalStateException rejected) {return false;} }));
            gate.countDown();int accepted=0;for(var job:jobs)if(job.get())accepted++;
            assertThat(accepted).isEqualTo(1);
        }
        var reloaded=new GygInventoryDayRepositoryAdapter(new JdbcAggregateStore(ds)).findById(id).orElseThrow();
        assertThat(reloaded.held("DAY",NOW)).isEqualTo(6);
        assertThat(reloaded.available("DAY",pool.snapshot().limit(),false,NOW)).isEqualTo(4);
        var claim=reloaded.snapshot().claims().getFirst().id();var booking=UUID.randomUUID();
        tx.executeWithoutResult(status->{handler.confirm(id,claim,booking);handler.confirm(id,claim,booking);});
        assertThat(days.findById(id).orElseThrow().booked("DAY")).isEqualTo(6);
        assertThatThrownBy(()->tx.executeWithoutResult(status->{handler.release(id,claim);throw new IllegalStateException("simulate booking cancellation failure");})).hasMessageContaining("simulate");
        assertThat(days.findById(id).orElseThrow().booked("DAY")).isEqualTo(6);
        tx.executeWithoutResult(status->{handler.release(id,claim);handler.release(id,claim);});
        assertThat(days.findById(id).orElseThrow().available("DAY",pool.snapshot().limit(),false,NOW)).isEqualTo(10);
    }
    @Test void oldInventorySnapshotsRemainReadableButCannotAdvertiseSeats() {
        var codec=new GygSnapshotCodec();
        String old="""
        {"id":{"environment":"SANDBOX","poolId":"00000000-0000-0000-0000-000000000001","date":"2026-09-20"},"zone":"UTC","unit":"PERSON","capacity":{"kind":"day-pool","allocatedUnits":20},"claims":[]}
        """;
        var day=GygInventoryDay.restore(codec.read(old,GygInventoryDay.State.class),0);
        assertThat(day.available("DAY",new GygSeatLimit(GygSeatLimit.Mode.ALL_AVAILABLE,null),false,NOW)).isZero();
    }
    @Test void commandJournalReplaysExactlyAndRejectsConflictingKeys() {
        var journal=new JdbcInventoryJournal(new JdbcAggregateStore(ds));var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var key=UUID.randomUUID().toString();
        String first=tx.execute(status->journal.execute(ChannelEnvironment.SANDBOX,key,Map.of("limit",10),String.class,()->"saved"));
        String replay=tx.execute(status->journal.execute(ChannelEnvironment.SANDBOX,key,Map.of("limit",10),String.class,()->{throw new AssertionError("must replay");}));
        assertThat(first).isEqualTo("saved"); assertThat(replay).isEqualTo(first);
        assertThatThrownBy(()->tx.execute(status->journal.execute(ChannelEnvironment.SANDBOX,key,Map.of("limit",20),String.class,()->"wrong"))).hasMessageContaining("Idempotency");
    }
    @Test void adminBindsThreeOptionsAcrossProductsAndKeepsAnotherExcursionIndependent() {
        var store=new JdbcAggregateStore(ds);var pools=new GygInventoryPoolRepositoryAdapter(store);var days=new GygInventoryDayRepositoryAdapter(store);
        var products=new GygProductRepositoryAdapter(store);var journal=new JdbcInventoryJournal(store);
        var manager=new DataSourceTransactionManager(ds);var tx=new TransactionTemplate(manager);
        UUID source=UUID.randomUUID(),secondSource=UUID.randomUUID(),actor=UUID.randomUUID();
        var env=ChannelEnvironment.SANDBOX;var date=LocalDate.of(2026,9,20);
        var first=GygProduct.createDraft(UUID.randomUUID(),env,ProductContent.empty(),List.of(option(source),option(source),option(secondSource)),actor,NOW);
        var second=GygProduct.createDraft(UUID.randomUUID(),env,ProductContent.empty(),List.of(option(source)),actor,NOW);
        tx.executeWithoutResult(status->{products.save(first);products.save(second);});
        var handler=new InventoryAdminHandler(pools,days,products,q->SourceSeatAvailabilityGateway.Outcome.missing("No fixture"),journal,journal,Clock.fixed(NOW,ZoneOffset.UTC),manager);
        var firstIds=first.snapshot().options().stream().filter(o->o.mapping().excursionId().equals(source)).map(GygOption.State::id).toList();
        var context=new UseCaseContract.AdminContext(env,actor,Optional.of(UUID.randomUUID().toString()));
        var prepare=new InventoryAdminUseCase.Prepare(context,first.snapshot().id(),0,source,firstIds,"Shared Cairo",date);
        var pool=handler.prepare(prepare);assertThat(handler.prepare(prepare)).isEqualTo(pool);
        var bound=handler.prepare(new InventoryAdminUseCase.Prepare(new UseCaseContract.AdminContext(env,actor,Optional.of(UUID.randomUUID().toString())),
            second.snapshot().id(),0,source,List.of(second.snapshot().options().getFirst().id()),"Another name",date));
        assertThat(bound.id()).isEqualTo(pool.id());assertThat(bound.options()).hasSize(3);
        assertThat(products.findById(env,first.snapshot().id()).orElseThrow().snapshot().options().get(2).configuration()).isNull();
        var snapshot=new SourceSeatSnapshot(env,source,date,ZoneOffset.UTC,SourceSeatSnapshot.Scope.DAY_POOL,1,NOW,NOW.plusSeconds(600),SourceSeatSnapshot.Origin.FAKE,true,List.of(LocalTime.of(8,0)),Map.of("DAY",new SourceSeatSnapshot.Seats(20,15)));
        handler.apply(snapshot);
        handler.refresh(new InventoryAdminUseCase.Refresh(new UseCaseContract.AdminContext(env,actor,Optional.of(UUID.randomUUID().toString())),pool.id(),date.plusDays(1)));
        var configured=handler.configure(new InventoryAdminUseCase.Configure(new UseCaseContract.AdminContext(env,actor,Optional.of(UUID.randomUUID().toString())),
            pool.id(),pool.version(),pool.label(),new GygSeatLimit(GygSeatLimit.Mode.CAPPED,10),false,date));
        assertThat(configured.buckets().getFirst().available()).isEqualTo(5);
        assertThat(handler.inspect(env,second.snapshot().id(),date).getFirst().buckets()).isEqualTo(configured.buckets());
    }
    private static GygProduct.DraftOption option(UUID source) {
        return new GygProduct.DraftOption(new ExcursionMapping(source,new DraftAttendance(DraftAttendance.Kind.PICKUP,UUID.randomUUID(),UUID.randomUUID())),null,null);
    }
}
