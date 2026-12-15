package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.web.inbound.GygReservationController;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Disposable PostgreSQL, real transactions/repositories/claims/query. No application database. */
class SavedReservationFlowTest {
    static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:17-alpine");
    static final ChannelEnvironment ENV=ChannelEnvironment.SANDBOX;
    static final Instant NOW=Instant.parse("2026-09-13T10:00:00Z");
    static final LocalDate DATE=LocalDate.of(2026,10,31);
    static final LocalTime AM=LocalTime.of(4,30), PM=LocalTime.of(10,30);
    static DriverManagerDataSource ds;
    GygProductRepositoryAdapter products; GygInventoryPoolRepositoryAdapter pools;
    GygInventoryDayRepositoryAdapter days; GygReservationRepositoryAdapter reservations;
    JdbcPreparedOptionDepartures prices; JdbcGygConfigurationRepository settings; JdbcInventoryJournal journal;
    QueryOptionAvailability availability; ReserveOptionDeparture handler; SharedSeatClaimsHandler claims;
    DataSourceTransactionManager manager; TransactionTemplate tx; MutableClock clock;
    GygProduct product; GygInventoryPool pool; UUID source,actor;
    List<GygOption.State> options;
    static Money money(String value){return new Money(new BigDecimal(value),Currency.USD);}
    @BeforeAll static void database(){
        DB.start(); ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        new ResourceDatabasePopulator(java.util.stream.Stream.of("V26__getyourguide_domain_repositories.sql","V28__gyg_shared_seat_pools.sql",
                "V29__gyg_configuration.sql","V30__gyg_private_departures.sql","V31__gyg_option_departures.sql","V32__gyg_reservation_retry_lookup.sql")
                .map(p -> new ClassPathResource("db/migration/"+p)).toArray(ClassPathResource[]::new)).execute(ds);
    }
    @AfterAll static void close(){DB.stop();}
    @BeforeEach void setup(){
        new JdbcTemplate(ds).update("delete from gyg_configuration");
        clock=new MutableClock(); var store=new JdbcAggregateStore(ds);
        products=new GygProductRepositoryAdapter(store); pools=new GygInventoryPoolRepositoryAdapter(store);
        days=new GygInventoryDayRepositoryAdapter(store); reservations=new GygReservationRepositoryAdapter(store);
        prices=new JdbcPreparedOptionDepartures(store); settings=new JdbcGygConfigurationRepository(new JdbcTemplate(ds)); journal=new JdbcInventoryJournal(store);
        manager=new DataSourceTransactionManager(ds); tx=new TransactionTemplate(manager);
        claims=new SharedSeatClaimsHandler(pools,days,journal,clock);
        availability=new QueryOptionAvailability(products,pools,days,prices,settings,mock(PreparedPrivateDepartureRepository.class),clock);
        handler=newHandler(reservations); source=UUID.randomUUID(); actor=UUID.randomUUID();
        settings.save(new GygConfiguration(ENV,0,new BigDecimal("30"),24,actor,NOW),-1);
        tx.executeWithoutResult(s -> {
            var draftPool=GygInventoryPool.create(ENV,source,"Shared test pool",actor,NOW);
            draftPool.configure("Shared test pool",new GygSeatLimit(GygSeatLimit.Mode.CAPPED,10),false,actor,NOW);
            pool=pools.save(draftPool);
            var drafts=List.of(new GygProduct.DraftOption(new ExcursionMapping(source,new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null),
                    new GygProduct.DraftOption(new ExcursionMapping(source,new DraftAttendance(DraftAttendance.Kind.PICKUP,UUID.randomUUID(),UUID.randomUUID())),null,null));
            var draft=GygProduct.createDraft(UUID.randomUUID(),ENV,ProductContent.empty(),drafts,actor,NOW);
            for(var option:draft.snapshot().options()){
                var id=option.id();
                var selected=option.mapping().attendance();
                draft.configureOptionAttendance(id,selected.kind()==DraftAttendance.Kind.MEETING_POINT?new Attendance.MeetingPoint("Marina"):
                        new Attendance.PickupZoneGroup("Other area",List.of(new Attendance.PickupArea(selected.areaId(),selected.transferRuleId()))),actor,NOW);
                draft.configureOptionSchedule(id,new OptionSchedulePolicy.InheritSourceDepartures(),actor,NOW);
                draft.configureOptionPricing(id,new RetailPricingPolicy.FromSource(Currency.USD,new BigDecimal("10"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION),actor,NOW);
                draft.configureOptionTicketing(id,new TicketingPolicy.Individual(List.of(
                    new CategoryDefinition(TicketCategory.ADULT,new AgeRange(13,120),new QuantityRange(1,20),SourceFare.ADULT),
                    new CategoryDefinition(TicketCategory.CHILD,new AgeRange(8,12),new QuantityRange(0,20),SourceFare.CHILD_BY_AGE)),new QuantityRange(1,20)),actor,NOW);
                draft.bindOptionInventory(id,new InventoryBinding(pool.snapshot().id(),CapacityUnit.PERSON,CapacityConsumption.PER_PARTICIPANT),actor,NOW);
            }
            product=products.save(draft); options=product.snapshot().options();
            var day=GygInventoryDay.create(dayId());
            day.apply(new SourceSeatSnapshot(ENV,source,DATE,ZoneId.of("Africa/Cairo"),SourceSeatSnapshot.Scope.DAY_POOL,1,NOW,NOW.plus(Duration.ofDays(4)),SourceSeatSnapshot.Origin.FAKE,true,List.of(AM,PM),Map.of("DAY",new SourceSeatSnapshot.Seats(20,0))),source);
            days.save(day);
            for(var option:options)for(var time:List.of(AM,PM)) prices.save(new PreparedOptionDeparture(ENV,option.supplierProductId(),option.configurationRevision(),0,departure(time),
                    List.of(new CategoryRetailPrice(TicketCategory.ADULT,money("100"),null),new CategoryRetailPrice(TicketCategory.CHILD,money("50"),null)),NOW,NOW.plus(Duration.ofDays(4)),null));
        });
    }
    ReserveOptionDeparture newHandler(GygReservationRepository repository){return new ReserveOptionDeparture(products,pools,days,repository,bookingRepository(),availability,claims,clock,manager);}
    InventoryDayId dayId(){return new InventoryDayId(ENV,pool.snapshot().id(),DATE);}
    Departure departure(LocalTime time){var value=DATE.atTime(time).atZone(ZoneId.of("Africa/Cairo")); return new Departure(DATE,time,value.getZone(),value.getOffset());}
    ParticipantConfiguration party(int adults,int children){var lines=new ArrayList<ParticipantLine>(); if(adults!=0)lines.add(new ParticipantLine(TicketCategory.ADULT,adults,null));if(children!=0)lines.add(new ParticipantLine(TicketCategory.CHILD,children,null));return new ParticipantConfiguration(lines);}
    ReserveDepartureUseCase.Command command(int option,LocalTime time,String ref,ParticipantConfiguration party){return new ReserveDepartureUseCase.Command(ENV,options.get(option).supplierProductId(),departure(time),party,new GygReferences(ref,"activity"));}
    int available(int index,LocalTime time){var d=departure(time);var start=OffsetDateTime.of(d.date(),d.startTime(),d.offset());return availability.execute(new QueryAvailabilityUseCase.Query(ENV,options.get(index).supplierProductId(),start,start)).getSuccess().orElseThrow().occurrences().getFirst().vacancies().orElseThrow();}
    ReservationView hold(ReserveDepartureUseCase.Command c){return handler.execute(c).getSuccess().orElseThrow();}
    FailureKind failure(ReserveDepartureUseCase.Command c){return handler.execute(c).fold(x->null,Failure::kind);}

    @Test void holdsAdultAndChildSeatsAcrossOptionsAndStartsWithFrozenQuote(){
        var r=hold(command(0,AM,"party",party(2,1)));
        assertThat(r.quote().total()).isEqualTo(money("250"));assertThat(r.expiresAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(r.departure().inventoryBucket()).isInstanceOf(InventoryBucketReference.DayPool.class);
        assertThat(available(1,AM)).isEqualTo(7);assertThat(available(1,PM)).isEqualTo(7);
        assertThat(reservations.findByReference(ENV,r.reference())).isPresent();
    }
    @Test void catalogBookingMaximumReturnsParticipantErrorBeforeCheckingDepartureCapacity() throws Exception {
        var ticketSource=new Source(Currency.USD,false,8,true,1,null,
            List.of(new ChildPolicy("BOTH",List.of(new ChildBand(8,12,50)))));
        var proposal=CatalogTicketingMapper.derive(ticketSource,false);
        var ticketing=new TicketingPolicy.Individual(proposal.bands().stream().map(b->new CategoryDefinition(
            b.category(),b.ages(),new QuantityRange(0,10),b.sourceFare())).toList(),new QuantityRange(1,10),true);
        CatalogTicketingMapper.validate(ticketSource,false,ticketing,proposal.fingerprint());
        tx.executeWithoutResult(s->{
            var saved=products.findByIdForUpdate(ENV,product.snapshot().id()).orElseThrow();
            saved.configureOptionTicketing(options.getFirst().id(),ticketing,actor,NOW);
            product=products.save(saved);options=product.snapshot().options();
            var changed=options.getFirst();
            for(var offer:prices.find(ENV,changed.supplierProductId(),NOW,NOW.plus(Duration.ofDays(100))))
                prices.save(new PreparedOptionDeparture(ENV,offer.supplierProductId(),changed.configurationRevision(),0,
                    offer.departure(),offer.prices(),offer.preparedAt(),offer.validUntil(),null));
        });
        var properties=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        var mvc=MockMvcBuilders.standaloneSetup(new GygReservationController(handler,properties,ENV))
            .addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest").build();
        var start=OffsetDateTime.of(DATE,AM,departure(AM).offset());
        var body="""
            {"data":{"productId":"%s","dateTime":"%s","bookingItems":[{"category":"ADULT","count":11}],"gygBookingReference":"over-channel-limit"}}
            """.formatted(options.getFirst().supplierProductId().value(),start);
        mvc.perform(post("/1/reserve").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PARTICIPANTS_CONFIGURATION"))
            .andExpect(jsonPath("$.participantsConfiguration.min").value(1))
            .andExpect(jsonPath("$.participantsConfiguration.max").value(10));
        assertThat(days.findById(dayId()).orElseThrow().snapshot().claims()).isEmpty();
        assertThat(available(0,AM)).isEqualTo(10);
        hold(command(0,AM,"at-channel-limit",party(10,0)));
        assertThat(available(0,AM)).isZero();
        assertThat(failure(command(0,AM,"within-limit-but-sold-out",party(1,0)))).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
    }
    @Test void retriesSurviveRestartReorderedItemsOffsetsAndSettingsChanges(){
        var c=command(0,AM,"retry",party(2,1));var first=hold(c);
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("35"),24,actor,NOW),0);
        handler=newHandler(reservations);clock.now=NOW.plusSeconds(30);
        var utc=OffsetDateTime.of(c.departure().date(),c.departure().startTime(),c.departure().offset()).withOffsetSameInstant(ZoneOffset.UTC);
        var changed=new ReserveDepartureUseCase.Command(ENV,c.supplierProductId(),new Departure(utc.toLocalDate(),utc.toLocalTime(),ZoneOffset.UTC,ZoneOffset.UTC),
                new ParticipantConfiguration(c.participants().lines().reversed()),c.gygReferences());
        var repeated=hold(changed);assertThat(repeated).isEqualTo(first);
        assertThat(days.findById(dayId()).orElseThrow().snapshot().claims()).hasSize(1);
    }
    @Test void expiredIdenticalRequestCanCreateAFreshHold(){
        var c=command(0,AM,"expired",party(2,0));var first=hold(c);clock.now=NOW.plusSeconds(3601);
        assertThat(available(1,AM)).isEqualTo(10);
        var next=hold(c);assertThat(next.reference()).isNotEqualTo(first.reference());assertThat(next.expiresAt()).isEqualTo(clock.now.plusSeconds(3600));
        assertThat(available(1,AM)).isEqualTo(8);
    }
    @Test void amendmentsGetDistinctHoldsButDoNotReleaseOriginalPromise(){
        var first=hold(command(0,AM,"amend",party(2,0)));var next=hold(command(1,PM,"amend",party(3,0)));
        assertThat(next.reference()).isNotEqualTo(first.reference());assertThat(available(0,AM)).isEqualTo(5);
    }
    @Test void concurrentSiblingRequestsCannotOversell(){
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);
            var futures=java.util.stream.IntStream.range(0,2).mapToObj(i -> executor.submit(() -> {gate.await();return handler.execute(command(i,AM,"race-"+i,party(6,0)));})).toList();
            gate.countDown();var results=futures.stream().map(f->{try{return f.get(15,TimeUnit.SECONDS);}catch(Exception e){throw new AssertionError(e);}}).toList();
            assertThat(results.stream().filter(r->r.getSuccess().isPresent())).hasSize(1);assertThat(available(0,AM)).isEqualTo(4);
            assertThat(results.stream().filter(r->r.getSuccess().isEmpty()).findFirst().orElseThrow().fold(x->null,Failure::kind)).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        }
    }
    @Test void concurrentIdenticalRetriesCreateExactlyOneHold(){
        var c=command(0,AM,"concurrent-retry",party(6,0));
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);var a=executor.submit(()->{gate.await();return hold(c);});var b=executor.submit(()->{gate.await();return hold(c);});gate.countDown();
            try{assertThat(a.get(15,TimeUnit.SECONDS).reference()).isEqualTo(b.get(15,TimeUnit.SECONDS).reference());}catch(Exception e){throw new AssertionError(e);}
            assertThat(available(1,AM)).isEqualTo(4);assertThat(days.findById(dayId()).orElseThrow().snapshot().claims()).hasSize(1);
        }
    }
    @Test void persistenceFailureRollsBackClaimAndChangeNotification(){
        var broken=spy(reservations);doThrow(new IllegalStateException("forced save failure")).when(broken).save(any());
        var before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        handler=newHandler(broken);
        assertThatThrownBy(()->hold(command(0,AM,"rollback",party(2,0)))).hasMessage("forced save failure");
        assertThat(available(0,AM)).isEqualTo(10);assertThat(days.findById(dayId()).orElseThrow().snapshot().claims()).isEmpty();
        assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before);
    }
    @Test void invalidPartyCategoriesAndQuantitiesNeverClaimCapacity(){
        assertThat(failure(command(0,AM,"unknown-category",new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.YOUTH,1,null)))))).isEqualTo(FailureKind.INVALID_TICKET_CATEGORY);
        for(var p:List.of(party(-1,0),party(21,0),party(0,1),new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.ADULT,1,2)))))
            assertThat(failure(command(0,AM,"invalid",p))).isEqualTo(FailureKind.INVALID_PARTICIPANTS_CONFIGURATION);
        assertThat(available(0,AM)).isEqualTo(10);
        // GetYourGuide may repeat a category (one item per group); repeated items merge into one line instead of failing.
        var merged=hold(command(0,AM,"duplicate",new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.ADULT,1,null),new ParticipantLine(TicketCategory.ADULT,1,null)))));
        assertThat(merged.participants().lines()).containsExactly(new ParticipantLine(TicketCategory.ADULT,2,null));assertThat(available(0,AM)).isEqualTo(8);
    }
    @Test void rejectsWrongTimeEnvironmentParentMissingPriceAndStaleInventory(){
        assertThat(failure(command(0,LocalTime.NOON,"time",party(1,0)))).isEqualTo(FailureKind.UNSUPPORTED_DEPARTURE);
        var c=command(0,AM,"identity",party(1,0));
        for(var changed:List.of(new ReserveDepartureUseCase.Command(ChannelEnvironment.PRODUCTION,c.supplierProductId(),c.departure(),c.participants(),c.gygReferences()),
                new ReserveDepartureUseCase.Command(ENV,new SupplierProductId(product.snapshot().id().toString()),c.departure(),c.participants(),c.gygReferences())))
            assertThat(failure(changed)).isEqualTo(FailureKind.NOT_FOUND);
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("35"),24,actor,NOW),0);
        // Prepared prices that no longer match the GYG settings are skipped, so the departure is not offered rather than failing the request.
        assertThat(failure(c)).isEqualTo(FailureKind.UNSUPPORTED_DEPARTURE);
    }
    @Test void pauseExpiryAndCutoffRejectNewHolds(){
        tx.executeWithoutResult(s->{var p=pools.find(ENV,pool.snapshot().id()).orElseThrow();p.configure("Shared test pool",p.snapshot().limit(),true,actor,NOW);pools.save(p);});
        assertThat(failure(command(0,AM,"paused",party(1,0)))).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        tx.executeWithoutResult(s->{var p=pools.find(ENV,pool.snapshot().id()).orElseThrow();p.configure("Shared test pool",p.snapshot().limit(),false,actor,NOW);pools.save(p);});
        clock.now=NOW.plus(Duration.ofDays(5));assertThat(failure(command(0,AM,"stale",party(1,0)))).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        clock.now=NOW;settings.save(new GygConfiguration(ENV,1,new BigDecimal("30"),2000,actor,NOW),0);
        tx.executeWithoutResult(s->{for(var option:options)for(var offer:prices.find(ENV,option.supplierProductId(),NOW,NOW.plus(Duration.ofDays(100))))
            prices.save(new PreparedOptionDeparture(ENV,offer.supplierProductId(),offer.optionRevision(),1,offer.departure(),offer.prices(),offer.preparedAt(),offer.validUntil(),null));});
        assertThat(failure(command(0,AM,"cutoff",party(1,0)))).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
    }
    ReleaseOptionReservation releaser(GygReservationRepository repository){return new ReleaseOptionReservation(repository,pools,days,claims,clock,manager);}
    ReleaseReservationUseCase.Command releaseCommand(ReservationView held){return new ReleaseReservationUseCase.Command(ENV,held.reference(),held.gygReferences());}
    @Test void cancellationRestoresSharedSeatsOnceAndSurvivesRestart(){
        var held=hold(command(0,AM,"release",party(2,1)));
        var release=releaser(reservations);
        var first=release.execute(releaseCommand(held)).getSuccess().orElseThrow();
        assertThat(first.previousState()).isEqualTo(ReservationState.HELD);assertThat(first.state()).isEqualTo(ReservationState.RELEASED);
        assertThat(available(0,AM)).isEqualTo(10);assertThat(available(1,PM)).isEqualTo(10);
        long version=days.findById(dayId()).orElseThrow().version();
        long changes=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        var repeated=releaser(reservations).execute(releaseCommand(held)).getSuccess().orElseThrow();
        assertThat(repeated.previousState()).isEqualTo(ReservationState.RELEASED);
        assertThat(days.findById(dayId()).orElseThrow().version()).isEqualTo(version);
        assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(changes);
        assertThat(hold(command(0,AM,"release",party(2,1))).reference()).isNotEqualTo(held.reference());
    }
    @Test void cancellationValidatesOwnershipEvenOnRepeatedRelease(){
        var held=hold(command(0,AM,"owner",party(2,0)));var release=releaser(reservations);
        var wrongBooking=new ReleaseReservationUseCase.Command(ENV,held.reference(),new GygReferences("another",null));
        var wrongActivity=new ReleaseReservationUseCase.Command(ENV,held.reference(),new GygReferences(held.gygReferences().bookingReference(),"another"));
        var wrongProduct=new ReleaseReservationUseCase.Command(ENV,held.reference(),options.get(1).supplierProductId(),held.gygReferences());
        for(var c:List.of(wrongBooking,wrongActivity,wrongProduct))assertThat(release.execute(c).fold(x->null,Failure::kind)).isEqualTo(FailureKind.REFERENCE_MISMATCH);
        assertThat(available(0,AM)).isEqualTo(8);
        // GYG may omit the optional activity reference.
        assertThat(release.execute(new ReleaseReservationUseCase.Command(ENV,held.reference(),new GygReferences(held.gygReferences().bookingReference(),null))).getSuccess()).isPresent();
        assertThat(release.execute(wrongBooking).fold(x->null,Failure::kind)).isEqualTo(FailureKind.REFERENCE_MISMATCH);
    }
    @Test void cancellationDoesNotRequireCurrentPricesScheduleOrSourceReadiness(){
        var held=hold(command(0,AM,"changed",party(2,0)));
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("40"),8760,actor,NOW),0);
        tx.executeWithoutResult(s->{
            var d=days.findById(dayId()).orElseThrow();d.sourceUnavailable("Source offline");days.save(d);
            var p=pools.find(ENV,pool.snapshot().id()).orElseThrow();p.configure("Paused",p.snapshot().limit(),true,actor,NOW);pools.save(p);
            var owner=products.findById(ENV,product.snapshot().id()).orElseThrow();owner.configureOptionSchedule(options.get(0).id(),new OptionSchedulePolicy.RestrictSourceDepartures(Set.of(PM),List.of()),actor,NOW);products.save(owner);
        });
        assertThat(releaser(reservations).execute(releaseCommand(held)).getSuccess()).isPresent();
        assertThat(days.findById(dayId()).orElseThrow().committed("DAY",NOW)).isZero();
    }
    @Test void expiredCancellationDoesNotFreeAnotherReservationsSeats(){
        var first=hold(command(0,AM,"old",party(3,0)));clock.now=NOW.plusSeconds(3601);
        var fresh=hold(command(1,AM,"new",party(4,0)));
        var release=releaser(reservations);var result=release.execute(releaseCommand(first)).getSuccess().orElseThrow();
        assertThat(result.state()).isEqualTo(ReservationState.EXPIRED);assertThat(available(1,PM)).isEqualTo(6);
        assertThat(release.execute(releaseCommand(first)).getSuccess()).isPresent();assertThat(available(0,AM)).isEqualTo(6);
        assertThat(reservations.findByReference(ENV,fresh.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.HELD);
    }
    @Test void unknownAndCrossEnvironmentCancellationHaveNoEffects(){
        var held=hold(command(0,AM,"isolation",party(2,0)));var release=releaser(reservations);
        for(var c:List.of(new ReleaseReservationUseCase.Command(ChannelEnvironment.PRODUCTION,held.reference(),held.gygReferences()),
                new ReleaseReservationUseCase.Command(ENV,new SupplierReservationReference("missing"),held.gygReferences())))
            assertThat(release.execute(c).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(available(0,AM)).isEqualTo(8);
    }
    @Test void cancellationCannotReleaseAConsumedBookingClaim(){
        var held=hold(command(0,AM,"consumed",party(2,0)));
        tx.executeWithoutResult(s->{var r=reservations.findByReference(ENV,held.reference()).orElseThrow();claims.confirm(dayId(),r.snapshot().inventoryClaimId(),UUID.randomUUID());r.consume(NOW);reservations.save(r);});
        assertThat(releaser(reservations).execute(releaseCommand(held)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(available(0,AM)).isEqualTo(8);assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isEqualTo(2);
    }
    @Test void concurrentCancellationsReleaseOnlyOnce(){
        var held=hold(command(0,AM,"concurrent-release",party(3,0)));var release=releaser(reservations);
        long before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);var a=executor.submit(()->{gate.await();return release.execute(releaseCommand(held));});var b=executor.submit(()->{gate.await();return release.execute(releaseCommand(held));});gate.countDown();
            try{assertThat(a.get(15,TimeUnit.SECONDS).getSuccess()).isPresent();assertThat(b.get(15,TimeUnit.SECONDS).getSuccess()).isPresent();}catch(Exception e){throw new AssertionError(e);}
        }
        assertThat(available(1,AM)).isEqualTo(10);
        assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before+1);
    }
    @Test void cancellationSaveFailureRollsBackClaimAndNotification(){
        var held=hold(command(0,AM,"release-rollback",party(3,0)));
        long before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        var broken=spy(reservations);doThrow(new IllegalStateException("forced cancellation failure")).when(broken).save(any());
        assertThatThrownBy(()->releaser(broken).execute(releaseCommand(held))).hasMessage("forced cancellation failure");
        assertThat(reservations.findByReference(ENV,held.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.HELD);
        assertThat(available(0,AM)).isEqualTo(7);
        assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before);
    }

    GygBookingRepositoryAdapter bookingRepository(){return new GygBookingRepositoryAdapter(new JdbcAggregateStore(ds));}
    ConfirmOptionBooking booker(GygBookingRepository repository){return new ConfirmOptionBooking(reservations,repository,pools,days,claims,clock,manager);}
    ConfirmBookingUseCase.Command confirmation(ReservationView r){return new ConfirmBookingUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences(),r.departure().advertisedDeparture(),r.participants(),SuppliedRetailPrice.of(r.quote()),List.of(new Traveler("Test","Guest",null,null)),Optional.of(new PickupDetails(null,null,"Meeting point request","en")));}
    @Test void bookingConfirmsFrozenSeatsAndPersistsTicketsAndOperationalDetails(){
        var r=hold(command(0,AM,"book",party(2,1)));var b=booker(bookingRepository()).execute(confirmation(r)).getSuccess().orElseThrow();
        assertThat(b.tickets()).hasSize(3);assertThat(b.acceptedPrice().total()).isEqualTo(money("250"));
        assertThat(b.reference().value()).startsWith("NJT-B-").hasSizeLessThanOrEqualTo(25);assertThat(r.reference().value()).startsWith("NJT-R-").hasSizeLessThanOrEqualTo(25);
        assertThat(available(1,PM)).isEqualTo(7);assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isEqualTo(3);
        assertThat(reservations.findByReference(ENV,r.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.CONSUMED);
        var saved=bookingRepository().findByReference(ENV,b.reference()).orElseThrow().snapshot();
        assertThat(saved.tickets()).isEqualTo(b.tickets());assertThat(saved.pickup().requestedLanguage()).isEqualTo("en");assertThat(saved.pickup().notes()).isEqualTo("Meeting point request");
        assertThat(releaser(reservations).execute(releaseCommand(r)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_STATE);
    }
    @Test void bookingRetryAfterHoldExpiryAndRestartReturnsOriginalTickets(){
        var r=hold(command(0,AM,"book-retry",party(2,1)));var c=confirmation(r);var b=booker(bookingRepository()).execute(c).getSuccess().orElseThrow();
        clock.now=NOW.plusSeconds(4000);var utc=OffsetDateTime.of(c.departure().date(),c.departure().startTime(),c.departure().offset()).withOffsetSameInstant(ZoneOffset.UTC);
        var retry=new ConfirmBookingUseCase.Command(ENV,c.reservationReference(),c.supplierProductId(),c.gygReferences(),new Departure(utc.toLocalDate(),utc.toLocalTime(),ZoneOffset.UTC,ZoneOffset.UTC),new ParticipantConfiguration(c.participants().lines().reversed()),new SuppliedRetailPrice(c.suppliedRetailPrice().currency(),c.suppliedRetailPrice().lines().reversed(),c.suppliedRetailPrice().totalMinor(),false),List.of(),Optional.empty());
        assertThat(booker(bookingRepository()).execute(retry).getSuccess().orElseThrow()).isEqualTo(b);
        assertThat(bookingRepository().findByGygBookingReference(ENV,"book-retry",10)).hasSize(1);assertThat(available(0,AM)).isEqualTo(7);
    }
    @Test void activeBookingHonoursPromiseAfterConfigurationAndSourceChanges(){
        var r=hold(command(0,AM,"book-changed",party(2,0)));
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("40"),8760,actor,NOW),0);
        tx.executeWithoutResult(s->{var d=days.findById(dayId()).orElseThrow();d.sourceUnavailable("offline");days.save(d);var p=pools.find(ENV,pool.snapshot().id()).orElseThrow();p.configure("Paused",p.snapshot().limit(),true,actor,NOW);pools.save(p);});
        var b=booker(bookingRepository()).execute(confirmation(r)).getSuccess().orElseThrow();
        assertThat(b.acceptedPrice().total()).isEqualTo(money("200"));assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isEqualTo(2);
    }
    @Test void forgedPartyIdentityAndEnvironmentLeaveHoldUntouchedWhilePricesNeverFail(){
        var r=hold(command(0,AM,"book-forged",party(2,0)));var c=confirmation(r);var book=booker(bookingRepository());
        for(var changed:List.of(new ConfirmBookingUseCase.Command(ENV,c.reservationReference(),options.get(1).supplierProductId(),c.gygReferences(),c.departure(),c.participants(),c.suppliedRetailPrice(),c.travelers(),c.pickup()),new ConfirmBookingUseCase.Command(ENV,c.reservationReference(),c.supplierProductId(),c.gygReferences(),c.departure(),party(3,0),c.suppliedRetailPrice(),c.travelers(),c.pickup())))
            assertThat(book.execute(changed).fold(x->null,Failure::kind)).isEqualTo(FailureKind.REFERENCE_MISMATCH);
        assertThat(book.execute(new ConfirmBookingUseCase.Command(ChannelEnvironment.PRODUCTION,c.reservationReference(),c.supplierProductId(),c.gygReferences(),c.departure(),c.participants(),c.suppliedRetailPrice(),c.travelers(),c.pickup())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(available(0,AM)).isEqualTo(8);assertThat(bookingRepository().findByReservationId(ENV,r.id())).isEmpty();
        // The Supplier API forbids failing a booking because of the retail price: a foreign currency and amount confirm and are recorded as a deviation.
        var foreign=new ConfirmBookingUseCase.Command(ENV,c.reservationReference(),c.supplierProductId(),c.gygReferences(),c.departure(),c.participants(),
            new SuppliedRetailPrice("JPY",List.of(new SuppliedRetailPrice.Line(TicketCategory.ADULT,2,null,15000)),30000,false),c.travelers(),c.pickup());
        var b=book.execute(foreign).getSuccess().orElseThrow();
        assertThat(b.acceptedPrice().total()).isEqualTo(money("200"));assertThat(available(0,AM)).isEqualTo(8);
        var saved=bookingRepository().findByReference(ENV,b.reference()).orElseThrow().snapshot();
        assertThat(saved.suppliedPrice().deviates()).isTrue();assertThat(saved.suppliedPrice().currency()).isEqualTo("JPY");assertThat(saved.suppliedPrice().totalMinor()).isEqualTo(30000);
        assertThat(book.execute(c).getSuccess().orElseThrow()).isEqualTo(b);
    }
    @Test void bookingRetryAfterReReservationReplaysTheConfirmedBookingAndFreesTheRedundantHold(){
        var c=command(0,AM,"book-rereserve",party(2,0));var first=hold(c);var book=booker(bookingRepository());var b=book.execute(confirmation(first)).getSuccess().orElseThrow();
        // The hold has expired and GetYourGuide never saw the confirmation: it reserves again with the same reference and details...
        clock.now=NOW.plusSeconds(4000);var again=hold(c);
        assertThat(again.reference()).isEqualTo(first.reference());assertThat(again.state()).isEqualTo(ReservationState.CONSUMED);
        // ...then books: the original tickets come back, without a second booking or a second claim.
        assertThat(book.execute(confirmation(again)).getSuccess().orElseThrow()).isEqualTo(b);
        assertThat(bookingRepository().findByGygBookingReference(ENV,"book-rereserve",10)).hasSize(1);assertThat(available(0,AM)).isEqualTo(8);
        // A retry that omits the optional activity reference is the same request.
        var without=new ReserveDepartureUseCase.Command(ENV,c.supplierProductId(),c.departure(),c.participants(),new GygReferences("book-rereserve",null));
        assertThat(hold(without).reference()).isEqualTo(first.reference());
        // A booking that names a fresh hold for identical details replays too, and the redundant hold is released.
        var fresh=hold(command(0,AM,"book-fresh",party(2,0)));var confirmed=book.execute(confirmation(fresh)).getSuccess().orElseThrow();
        clock.now=NOW.plusSeconds(8000);
        var redundant=hold(command(0,PM,"book-fresh-2",party(1,0)));
        var replayed=book.execute(new ConfirmBookingUseCase.Command(ENV,redundant.reference(),fresh.option().supplierProductId(),new GygReferences("book-fresh","activity"),fresh.departure().advertisedDeparture(),fresh.participants(),SuppliedRetailPrice.of(fresh.quote()),List.of(),Optional.empty()));
        assertThat(replayed.fold(x->null,Failure::kind)).isEqualTo(FailureKind.REFERENCE_MISMATCH);
        assertThat(confirmed.reference()).isNotEqualTo(b.reference());
    }
    @Test void expiredAndReleasedReservationsCannotBeBooked(){
        var expired=hold(command(0,AM,"book-expired",party(2,0)));var released=hold(command(0,AM,"book-released",party(2,0)));
        releaser(reservations).execute(releaseCommand(released));clock.now=NOW.plusSeconds(3600);
        for(var r:List.of(expired,released))assertThat(booker(bookingRepository()).execute(confirmation(r)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.RESERVATION_EXPIRED);
        assertThat(available(0,AM)).isEqualTo(10);
    }
    @Test void concurrentBookingRetriesCommitOnlyOneBooking(){
        var r=hold(command(0,AM,"book-race",party(2,0)));var book=booker(bookingRepository());var c=confirmation(r);
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);var a=executor.submit(()->{gate.await();return book.execute(c).getSuccess().orElseThrow();});var b=executor.submit(()->{gate.await();return book.execute(c).getSuccess().orElseThrow();});gate.countDown();
            try{assertThat(a.get(15,TimeUnit.SECONDS)).isEqualTo(b.get(15,TimeUnit.SECONDS));}catch(Exception e){throw new AssertionError(e);}
        }
        assertThat(bookingRepository().findByGygBookingReference(ENV,"book-race",10)).hasSize(1);assertThat(available(0,AM)).isEqualTo(8);
    }
    @Test void bookingFailureRollsBackConsumedReservationClaimAndNotification(){
        var r=hold(command(0,AM,"book-rollback",party(2,0)));var broken=spy(bookingRepository());doThrow(new IllegalStateException("forced booking failure")).when(broken).save(any());
        var before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        assertThatThrownBy(()->booker(broken).execute(confirmation(r))).hasMessage("forced booking failure");
        assertThat(reservations.findByReference(ENV,r.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.HELD);
        assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isZero();assertThat(available(0,AM)).isEqualTo(8);
        assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before);
    }
    @Test void amendmentBookingsShareRemoteReferenceButHaveDistinctCommitments(){
        var a=hold(command(0,AM,"book-amend",party(2,0)));var book=booker(bookingRepository());var first=book.execute(confirmation(a)).getSuccess().orElseThrow();
        var b=hold(command(1,PM,"book-amend",party(3,0)));var next=book.execute(confirmation(b)).getSuccess().orElseThrow();
        assertThat(next.reference()).isNotEqualTo(first.reference());assertThat(available(0,AM)).isEqualTo(5);assertThat(bookingRepository().findByGygBookingReference(ENV,"book-amend",10)).hasSize(2);
    }

    @Test void cancelledBookingCannotBeReconfirmed(){
        var r=hold(command(0,AM,"book-cancelled",party(2,0)));var repository=bookingRepository();var book=booker(repository);var b=book.execute(confirmation(r)).getSuccess().orElseThrow();
        tx.executeWithoutResult(s->{pools.lock(ENV,pool.snapshot().id());var saved=repository.findByIdForUpdate(ENV,b.id()).orElseThrow();saved.cancel("Test cancellation",NOW);claims.release(dayId(),saved.snapshot().inventoryClaimId());repository.save(saved);});
        assertThat(book.execute(confirmation(r)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_STATE);assertThat(available(0,AM)).isEqualTo(10);
    }
    @Test void oldBookingSnapshotWithoutRequestedLanguageStillLoads(){
        var r=hold(command(0,AM,"old-snapshot",party(1,0)));var b=booker(bookingRepository()).execute(confirmation(r)).getSuccess().orElseThrow();
        var saved=bookingRepository().findById(ENV,b.id()).orElseThrow().snapshot();var codec=new GygSnapshotCodec();
        var oldJson=codec.write(saved).replace(",\"requestedLanguage\":\"en\"","");
        assertThat(oldJson).doesNotContain("requestedLanguage");var restored=codec.read(oldJson,GygBooking.State.class);
        assertThat(restored.pickup().requestedLanguage()).isNull();assertThat(restored.tickets()).isEqualTo(saved.tickets());
    }

    CancelOptionBooking canceller(GygBookingRepository repository){return new CancelOptionBooking(repository,pools,days,claims,clock,manager);}
    CancelBookingUseCase.Command cancelCommand(BookingView b){return new CancelBookingUseCase.Command(ENV,b.reference(),b.option().supplierProductId(),b.gygReferences(),Optional.of("GYG cancellation"));}
    BookingView confirmed(String ref,int adults,int children){return booker(bookingRepository()).execute(confirmation(hold(command(0,AM,ref,party(adults,children))))).getSuccess().orElseThrow();}
    @Test void bookingCancellationReleasesOnlyItsSeatsAndPreservesHistory(){
        var b=confirmed("cancel-book",2,1);var other=confirmed("keep-book",2,0);var held=hold(command(1,PM,"keep-hold",party(1,0)));
        var result=canceller(bookingRepository()).execute(cancelCommand(b)).getSuccess().orElseThrow();
        assertThat(result.previousState()).isEqualTo(BookingState.CONFIRMED);assertThat(result.state()).isEqualTo(BookingState.CANCELLED);
        assertThat(available(0,AM)).isEqualTo(7);assertThat(available(1,PM)).isEqualTo(7);
        var saved=bookingRepository().findById(ENV,b.id()).orElseThrow().snapshot();assertThat(saved.tickets()).isEqualTo(b.tickets());assertThat(saved.cancelledAt()).isEqualTo(NOW);
        assertThat(reservations.findByReference(ENV,b.reservationReference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.CONSUMED);
        assertThat(bookingRepository().findById(ENV,other.id()).orElseThrow().snapshot().state()).isEqualTo(BookingState.CONFIRMED);
        assertThat(reservations.findByReference(ENV,held.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.HELD);
    }
    @Test void repeatedBookingCancellationSurvivesRestartWithoutWritesEvenAfterDeparture(){
        var b=confirmed("cancel-repeat",2,0);var c=cancelCommand(b);canceller(bookingRepository()).execute(c);
        long version=days.findById(dayId()).orElseThrow().version();long events=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        clock.now=OffsetDateTime.of(DATE,AM,ZoneOffset.ofHours(2)).toInstant().plusSeconds(1);
        assertThat(canceller(bookingRepository()).execute(c).getSuccess().orElseThrow().previousState()).isEqualTo(BookingState.CANCELLED);
        assertThat(days.findById(dayId()).orElseThrow().version()).isEqualTo(version);assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(events);
        assertThat(bookingRepository().findById(ENV,b.id()).orElseThrow().snapshot().cancelledAt()).isEqualTo(NOW);
    }
    @Test void cancellationChecksOwnershipAndEnvironmentIncludingAfterCancellation(){
        var b=confirmed("cancel-owner",2,0);var cancel=canceller(bookingRepository());var c=cancelCommand(b);
        for(boolean repeated:List.of(false,true)){
            if(repeated)assertThat(cancel.execute(c).getSuccess()).isPresent();
            for(var forged:List.of(new CancelBookingUseCase.Command(ENV,c.bookingReference(),options.get(1).supplierProductId(),c.gygReferences(),Optional.empty()),new CancelBookingUseCase.Command(ENV,c.bookingReference(),c.supplierProductId(),new GygReferences("wrong",null),Optional.empty()),new CancelBookingUseCase.Command(ENV,c.bookingReference(),c.supplierProductId(),new GygReferences(c.gygReferences().bookingReference(),"wrong"),Optional.empty())))
                assertThat(cancel.execute(forged).fold(x->null,Failure::kind)).isEqualTo(FailureKind.REFERENCE_MISMATCH);
            assertThat(cancel.execute(new CancelBookingUseCase.Command(ChannelEnvironment.PRODUCTION,c.bookingReference(),c.supplierProductId(),c.gygReferences(),Optional.empty())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
            assertThat(available(0,AM)).isEqualTo(repeated?10:8);
        }
    }
    @Test void cancellationIgnoresNewPricesSourceReadinessAndPausedSales(){
        var b=confirmed("cancel-changed",2,0);
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("40"),8760,actor,NOW),0);
        tx.executeWithoutResult(s->{var d=days.findById(dayId()).orElseThrow();d.sourceUnavailable("offline");days.save(d);var p=pools.find(ENV,pool.snapshot().id()).orElseThrow();p.configure("Paused",p.snapshot().limit(),true,actor,NOW);pools.save(p);});
        assertThat(canceller(bookingRepository()).execute(cancelCommand(b)).getSuccess()).isPresent();assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isZero();assertThat(pools.find(ENV,pool.snapshot().id()).orElseThrow().snapshot().paused()).isTrue();
    }
    @Test void cancellationUsesExactStartInstantAndDoesNotApplySalesCutoff(){
        var b=confirmed("cancel-past",2,0);var next=confirmed("cancel-near",2,0);var start=OffsetDateTime.of(DATE,AM,ZoneOffset.ofHours(2)).toInstant();
        clock.now=start.minusSeconds(1);assertThat(canceller(bookingRepository()).execute(cancelCommand(next)).getSuccess()).isPresent();
        for(var now:List.of(start,start.plusSeconds(1))){clock.now=now;assertThat(canceller(bookingRepository()).execute(cancelCommand(b)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.BOOKING_IN_PAST);}
        assertThat(days.findById(dayId()).orElseThrow().booked("DAY")).isEqualTo(2);
    }
    @Test void partiallyRedeemedBookingCannotBeCancelled(){
        var b=confirmed("cancel-redeemed",2,0);var repository=bookingRepository();
        tx.executeWithoutResult(status->{var saved=repository.findByIdForUpdate(ENV,b.id()).orElseThrow();var s=saved.snapshot();var tickets=new ArrayList<>(s.tickets());var first=tickets.getFirst();tickets.set(0,new Ticket(first.category(),first.code(),first.codeType(),NOW));repository.save(GygBooking.restore(new GygBooking.State(s.id(),s.environment(),s.reference(),s.reservationId(),s.reservationReference(),s.gygReferences(),s.option(),s.departure(),s.participants(),s.acceptedPrice(),s.inventoryClaimId(),s.travelers(),s.pickup(),tickets,s.state(),s.confirmedAt(),s.cancelledAt(),s.cancellationReason()),saved.version()));});
        assertThat(canceller(repository).execute(cancelCommand(b)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.BOOKING_REDEEMED);assertThat(available(0,AM)).isEqualTo(8);
    }
    @Test void concurrentBookingCancellationsReleaseAndNotifyExactlyOnce(){
        var b=confirmed("cancel-race",3,0);var cancel=canceller(bookingRepository());var c=cancelCommand(b);long before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);var a=executor.submit(()->{gate.await();return cancel.execute(c).getSuccess().orElseThrow();});var next=executor.submit(()->{gate.await();return cancel.execute(c).getSuccess().orElseThrow();});gate.countDown();
            try{assertThat(List.of(a.get(15,TimeUnit.SECONDS).previousState(),next.get(15,TimeUnit.SECONDS).previousState())).containsExactlyInAnyOrder(BookingState.CONFIRMED,BookingState.CANCELLED);}catch(Exception e){throw new AssertionError(e);}
        }
        assertThat(available(0,AM)).isEqualTo(10);assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before+1);
    }
    @Test void cancellationPersistenceFailureRollsBackBookingClaimAndNotification(){
        var b=confirmed("cancel-rollback",3,0);var broken=spy(bookingRepository());doThrow(new IllegalStateException("forced cancellation save failure")).when(broken).save(any());long before=new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class);
        assertThatThrownBy(()->canceller(broken).execute(cancelCommand(b))).hasMessage("forced cancellation save failure");
        assertThat(bookingRepository().findById(ENV,b.id()).orElseThrow().snapshot().state()).isEqualTo(BookingState.CONFIRMED);assertThat(available(0,AM)).isEqualTo(7);assertThat(new JdbcTemplate(ds).queryForObject("select count(*) from gyg_inventory_changes",Long.class)).isEqualTo(before);
    }
    @Test void inconsistentClaimOwnershipFailsWithoutCancellingOrReleasingOtherCapacity(){
        var b=confirmed("cancel-corrupt",2,0);var brokenDays=spy(days);var original=days.findById(dayId()).orElseThrow();var state=original.snapshot();
        var fake=mock(GygInventoryDay.class);var other=state.claims().getFirst();var corrupt=new InventoryClaim.State(other.id(),other.reservationId(),UUID.randomUUID(),other.bucket(),other.units(),other.expiresAt(),other.state());
        // Read a real snapshot with just the claim owner corrupted; never write it to the test database.
        var codec=new GygSnapshotCodec();var json=codec.write(state).replace(other.bookingId().toString(),corrupt.bookingId().toString());
        when(fake.snapshot()).thenReturn(codec.read(json,GygInventoryDay.State.class));doReturn(Optional.of(fake)).when(brokenDays).findByIdForUpdate(dayId());
        var cancel=new CancelOptionBooking(bookingRepository(),pools,brokenDays,claims,clock,manager);
        assertThat(cancel.execute(cancelCommand(b)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INTERNAL_FAILURE);assertThat(available(0,AM)).isEqualTo(8);assertThat(bookingRepository().findById(ENV,b.id()).orElseThrow().snapshot().state()).isEqualTo(BookingState.CONFIRMED);
    }
    static class MutableClock extends Clock {
        Instant now=NOW;public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now;}
    }
}
