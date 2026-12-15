package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.external.FakePrivateResourceAvailabilityGateway;
import com.example.demo.getyourguide.internal.web.inbound.GygPrivateSandboxController;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.shared.domain.Result;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Uses disposable PostgreSQL, genuine repositories and real handler transactions; no application DB. */
class PrivateSandboxFlowTest {
    static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:17-alpine");
    static DriverManagerDataSource ds;
    ChannelEnvironment ENV=ChannelEnvironment.SANDBOX;
    static final Instant NOW=Instant.parse("2026-09-13T08:00:00Z");
    static final LocalDate DATE=LocalDate.of(2026,9,16);
    static final LocalTime AM=LocalTime.of(9,0),PM=LocalTime.of(14,0);
    static final UUID ACTOR=UUID.randomUUID(),RULE=UUID.randomUUID(),SCHEDULE=UUID.randomUUID();
    MutableClock clock;JdbcAggregateStore store;GygProductRepositoryAdapter products;GygInventoryPoolRepositoryAdapter pools;
    GygInventoryDayRepositoryAdapter days;GygReservationRepositoryAdapter reservations;GygBookingRepositoryAdapter bookings;
    JdbcPreparedPrivateDepartures offers;JdbcGygConfigurationRepository settings;JdbcInventoryJournal journal;
    PrivatePackageAdminHandler admin;PrivateSandboxBookingHandler handler;TransactionTemplate tx;DataSourceTransactionManager manager;
    GygProduct product;UUID sourceId,originalId;List<GygOption.State> options;MockMvc mvc;
    static Money money(String s){return new Money(new BigDecimal(s),Currency.EUR);}
    @BeforeAll static void database() {
        DB.start();ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V26__getyourguide_domain_repositories.sql"),
            new ClassPathResource("db/migration/V28__gyg_shared_seat_pools.sql"),new ClassPathResource("db/migration/V29__gyg_configuration.sql"),
            new ClassPathResource("db/migration/V30__gyg_private_departures.sql"),new ClassPathResource("db/migration/V31__gyg_option_departures.sql"),
            new ClassPathResource("db/migration/V32__gyg_reservation_retry_lookup.sql"),new ClassPathResource("db/migration/V33__gyg_product_state_check.sql"),
            new ClassPathResource("db/migration/V34__gyg_availability_delivery.sql"),new ClassPathResource("db/migration/V47__gyg_managed_private_departures.sql")).execute(ds);
    }
    @AfterAll static void close(){DB.stop();}
    @BeforeEach void setup(TestInfo test) {
        ENV=test.getTags().contains("managed")?ChannelEnvironment.PRODUCTION:ChannelEnvironment.SANDBOX;
        // Each case owns its outbox; old cases must not consume the worker's bounded batch.
        new JdbcTemplate(ds).update("delete from gyg_sandbox_pushes");
        new JdbcTemplate(ds).update("delete from gyg_inventory_changes");
        new JdbcTemplate(ds).update("delete from gyg_configuration");
        clock=new MutableClock();store=new JdbcAggregateStore(ds);products=new GygProductRepositoryAdapter(store);pools=new GygInventoryPoolRepositoryAdapter(store);
        days=new GygInventoryDayRepositoryAdapter(store);reservations=new GygReservationRepositoryAdapter(store);bookings=new GygBookingRepositoryAdapter(store);
        offers=new JdbcPreparedPrivateDepartures(store);settings=new JdbcGygConfigurationRepository(new JdbcTemplate(ds));journal=new JdbcInventoryJournal(store);
        manager=new DataSourceTransactionManager(ds);tx=new TransactionTemplate(manager);
        settings.save(new GygConfiguration(ENV,0,new BigDecimal("30"),24,ACTOR,NOW),-1);
        sourceId=UUID.randomUUID();
        OptionPricingSourceGateway source=id->Optional.of(new OptionPricingSourceGateway.Source(Currency.EUR,true,1,true,1,12,List.of()));
        OptionNetQuoteGateway quotes=(mapping,date,time,adults,ages)->{
            int n=adults+ages.size();var cost=n<=4?money("220"):n<=8?money("320"):money("400").add(money("15").multiply(n));
            if(!List.of(AM,PM).contains(time))return Result.failure(new OptionNetQuoteGateway.Failure("NO_START","No departure"));
            if(date.getMonthValue()>=11)cost=cost.add(money("20"));
            return Result.success(new OptionNetQuoteGateway.Quote("Africa/Cairo",false,SCHEDULE,RULE,cost,money("0"),List.of(new PreviewPriceCalculation.NetLine("Group",1,cost,money("0")))));
        };
        admin=new PrivatePackageAdminHandler(products,pools,days,source,journal,journal,new PrivatePackagePricing(quotes,source),offers,settings,new FakePrivateResourceAvailabilityGateway(),clock);
        handler=newHandler();
        var draft=GygProduct.createDraft(UUID.randomUUID(),ENV,ProductContent.empty(),List.of(new GygProduct.DraftOption(new ExcursionMapping(sourceId,new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),ACTOR,NOW);
        originalId=draft.snapshot().options().getFirst().id();
        draft.configureOptionAttendance(originalId,new Attendance.MeetingPoint("Marina"),ACTOR,NOW);
        draft.configureOptionSchedule(originalId,new OptionSchedulePolicy.InheritSourceDepartures(),ACTOR,NOW);
        draft.configureOptionPricing(originalId,new RetailPricingPolicy.FromSource(Currency.EUR,new BigDecimal("10"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION),ACTOR,NOW);
        product=tx.execute(s->products.save(draft));
        configure(4,false);configure(8,true);configure(12,true);reload();
        prepare(1,DATE);
        if(ENV==ChannelEnvironment.PRODUCTION) {
            tx.executeWithoutResult(s->{
                var p=products.findById(ENV,product.snapshot().id()).orElseThrow();
                for(var o:p.snapshot().options())p.enableOptionSales(o.id(),ACTOR,NOW);
                p.enableSales(ACTOR,NOW);products.save(p);
            });reload();
        }
        mvc=MockMvcBuilders.standaloneSetup(new GygPrivateSandboxController(handler,reservations,new JdbcGygProductQueries(ds),new GygProperties(null,null,null,null,null,null,null,null,null,null))).build();
    }
    PrivateSandboxBookingHandler newHandler(){return new PrivateSandboxBookingHandler(products,pools,days,reservations,bookings,offers,settings,new SharedSeatClaimsHandler(pools,days,journal,clock),journal,clock,manager);}
    AdminContext context(){return new AdminContext(ENV,ACTOR,Optional.of(UUID.randomUUID().toString()));}
    void reload(){product=products.findById(ENV,product.snapshot().id()).orElseThrow();options=product.snapshot().options();}
    void configure(int max,boolean copy){tx.execute(s->admin.configure(new PrivatePackageAdminUseCase.Configure(context(),product.snapshot().id(),originalId,product.version(),max,copy,null)));reload();}
    List<PreparedPrivateDeparture> prepare(int resources,LocalDate date){return ENV==ChannelEnvironment.SANDBOX
        ?tx.execute(s->admin.prepare(new PrivatePackageAdminUseCase.Prepare(context(),product.snapshot().id(),originalId,product.version(),date,List.of(AM,PM),resources)))
        :tx.execute(s->admin.prepareManaged(managed(resources,date)));}
    PrivatePackageAdminUseCase.PrepareManaged managed(int count,LocalDate date) {
        long version=days.findById(new InventoryDayId(ENV,GygInventoryPool.canonicalId(ENV,sourceId),date)).map(GygInventoryDay::version).orElse(-1L);
        return new PrivatePackageAdminUseCase.PrepareManaged(context(),product.snapshot().id(),originalId,product.version(),version,date,List.of(AM,PM),new PrivateResourceCapacity(count,12));
    }
    GygOption.State option(int max){return options.stream().filter(o->o.mapping().privatePackage().maximumParticipants()==max).findFirst().orElseThrow();}
    Departure departure(LocalTime time){var date=DATE.atTime(time).atZone(ZoneId.of("Africa/Cairo"));return new Departure(DATE,time,date.getZone(),date.getOffset());}
    ReserveDepartureUseCase.Command reserveCommand(int max,int size,String ref){return new ReserveDepartureUseCase.Command(ENV,option(max).supplierProductId(),departure(AM),new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.GROUP,1,size))),new GygReferences(ref,null));}
    int available(int max,LocalTime time){QueryAvailabilityUseCase reader=ENV==ChannelEnvironment.SANDBOX?handler:standardAvailability();return reader.execute(new QueryAvailabilityUseCase.Query(ENV,option(max).supplierProductId(),OffsetDateTime.of(DATE,time,departure(time).offset()),OffsetDateTime.of(DATE,time,departure(time).offset()))).getSuccess().orElseThrow().occurrences().getFirst().vacancies().orElseThrow();}
    QueryOptionAvailability standardAvailability(){return new QueryOptionAvailability(products,pools,days,new JdbcPreparedOptionDepartures(store),settings,offers,clock);}
    ReserveOptionDeparture standardReserve(){return new ReserveOptionDeparture(products,pools,days,reservations,bookings,standardAvailability(),new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);}
    ConfirmBookingUseCase.Command confirm(ReservationView r){return new ConfirmBookingUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences(),r.departure().advertisedDeparture(),r.participants(),SuppliedRetailPrice.of(r.quote()),List.of(),Optional.empty());}
    @Test void standardReserveUsesThePrivatePoolAndCanRetryAfterExpiry() {
        var query=new QueryOptionAvailability(products,pools,days,new JdbcPreparedOptionDepartures(store),settings,offers,clock);
        var reserve=new ReserveOptionDeparture(products,pools,days,reservations,bookings,query,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        var c=reserveCommand(4,3,"STANDARD-PRIVATE");var held=reserve.execute(c).getSuccess().orElseThrow();
        assertThat(held.quote().total()).isEqualTo(money("345.72"));assertThat(available(12,AM)).isZero();
        assertThat(reserve.execute(c).getSuccess().orElseThrow()).isEqualTo(held);
        assertThat(reserve.execute(reserveCommand(8,5,"OTHER-GROUP")).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        clock.now=NOW.plusSeconds(3601);
        assertThat(reserve.execute(c).getSuccess().orElseThrow().reference()).isNotEqualTo(held.reference());
        assertThat(available(4,AM)).isZero();assertThat(available(4,PM)).isEqualTo(1);
    }
    @Test void standardReserveValidatesPrivateGroupPartyBeforeTakingCapacity() {
        var query=new QueryOptionAvailability(products,pools,days,new JdbcPreparedOptionDepartures(store),settings,offers,clock);
        var reserve=new ReserveOptionDeparture(products,pools,days,reservations,bookings,query,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        assertThat(reserve.execute(reserveCommand(4,5,"TOO-LARGE")).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_PARTICIPANTS_CONFIGURATION);
        var c=reserveCommand(4,3,"PERSON");
        assertThat(reserve.execute(new ReserveDepartureUseCase.Command(ENV,c.supplierProductId(),c.departure(),new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.ADULT,1,null))),c.gygReferences())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_TICKET_CATEGORY);
        // Two GROUP items are GetYourGuide's way of asking for two groups: answer with the group limit so the portal learns it, not a validation failure.
        var two=reserve.execute(new ReserveDepartureUseCase.Command(ENV,c.supplierProductId(),c.departure(),new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.GROUP,1,2),new ParticipantLine(TicketCategory.GROUP,1,3))),c.gygReferences()));
        assertThat(two.fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_PARTICIPANTS_CONFIGURATION);
        String groupsMax=two.fold(x->null,f->f.issues().stream().filter(i->i.field().equals("groups.maximum")).findFirst().orElseThrow().message());assertThat(groupsMax).isEqualTo("1");
        assertThat(available(4,AM)).isEqualTo(1);
    }
    @Test void packagesShareOneResourceAndEachHasFixedPriceAcrossGroupSizesAndDates() {
        assertThat(options).hasSize(3);assertThat(options.stream().map(o->o.configuration().inventory().poolId()).distinct()).hasSize(1);
        var prices=offers.find(ENV,option(4).supplierProductId(),NOW,NOW.plus(Duration.ofDays(10)));
        assertThat(prices.getFirst().sellingPrice()).isEqualTo(money("345.72"));
        assertThat(offers.find(ENV,option(8).supplierProductId(),NOW,NOW.plus(Duration.ofDays(10))).getFirst().sellingPrice()).isEqualTo(money("502.86"));
        assertThat(offers.find(ENV,option(12).supplierProductId(),NOW,NOW.plus(Duration.ofDays(10))).getFirst().sellingPrice()).isEqualTo(money("911.43"));
        for(int size:List.of(1,4)) {
            var r=handler.execute(reserveCommand(4,size,UUID.randomUUID().toString())).getSuccess().orElseThrow();
            assertThat(r.quote().total()).isEqualTo(money("345.72"));assertThat(available(12,AM)).isZero();assertThat(available(12,PM)).isEqualTo(1);
            handler.execute(new ReleaseReservationUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences()));
        }
        var november=prepare(1,LocalDate.of(2026,11,3));
        assertThat(november.stream().filter(o->o.supplierProductId().equals(option(4).supplierProductId())).findFirst().orElseThrow().sellingPrice()).isEqualTo(money("377.15"));
    }
    @Test void reserveRetryConfirmationCancellationAndRestartKeepOneClaimAndStableTickets() {
        var c=reserveCommand(8,5,"GYG-RETRY");var r=handler.execute(c).getSuccess().orElseThrow();
        assertThat(handler.execute(c).getSuccess().orElseThrow().reference()).isEqualTo(r.reference());
        var utc=instant(c.departure()).atOffset(ZoneOffset.UTC);
        var alternate=new ReserveDepartureUseCase.Command(ENV,c.supplierProductId(),new Departure(utc.toLocalDate(),utc.toLocalTime(),ZoneOffset.UTC,ZoneOffset.UTC),c.participants(),c.gygReferences());
        assertThat(handler.execute(alternate).getSuccess().orElseThrow().reference()).isEqualTo(r.reference());
        var b=handler.execute(confirm(r)).getSuccess().orElseThrow();handler=newHandler();
        assertThat(handler.execute(confirm(r)).getSuccess().orElseThrow().tickets()).isEqualTo(b.tickets());
        assertThat(available(4,AM)).isZero();
        var cancel=new CancelBookingUseCase.Command(ENV,b.reference(),b.option().supplierProductId(),b.gygReferences(),Optional.empty());
        handler.execute(cancel);handler.execute(cancel);assertThat(available(4,AM)).isEqualTo(1);
        assertThat(handler.execute(confirm(r)).getSuccess()).isEmpty();
    }
    @Test void concurrentDifferentPackagesCannotSellTheSameBoat() throws Exception {
        var gate=new CountDownLatch(1);var jobs=new ArrayList<Future<Boolean>>();
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            for(int max:List.of(4,8,12)) jobs.add(executor.submit(()->{gate.await();return handler.execute(reserveCommand(max,2,UUID.randomUUID().toString())).getSuccess().isPresent();}));
            gate.countDown();int accepted=0;for(var job:jobs)if(job.get())accepted++;assertThat(accepted).isEqualTo(1);
        }
        assertThat(available(12,AM)).isZero();
    }
    @Test void expiryRestoresTheWholeResourceAndChangesDoNotRewriteHeldPrices() {
        var r=handler.execute(reserveCommand(4,2,"GYG-EXPIRE")).getSuccess().orElseThrow();clock.now=NOW.plusSeconds(3601);
        assertThat(available(4,AM)).isEqualTo(1);assertThat(handler.execute(confirm(r)).getSuccess()).isEmpty();
        new ReservationExpiryHandler(reservations,pools,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager).execute(new ExpireHoldsUseCase.Command(ENV,new PageRequest(100,Optional.empty())));
        assertThat(reservations.findByReference(ENV,r.reference()).orElseThrow().snapshot().state().name()).isEqualTo("EXPIRED");
        var held=handler.execute(reserveCommand(4,2,"GYG-FROZEN")).getSuccess().orElseThrow();
        settings.save(new GygConfiguration(ENV,1,new BigDecimal("35"),24,ACTOR,clock.instant()),0);
        assertThat(available(4,PM)).isZero();
        assertThat(handler.execute(confirm(held)).getSuccess().orElseThrow().acceptedPrice().total()).isEqualTo(money("345.72"));
    }
    @Test void rejectsBadPartyForgedPriceProductionAndPostHistoryReconfiguration() {
        assertThat(handler.execute(reserveCommand(4,5,"GYG-TOO-MANY")).getSuccess()).isEmpty();
        var r=handler.execute(reserveCommand(4,1,"GYG-OWNER")).getSuccess().orElseThrow();var valid=confirm(r);
        // A retail price in another currency never fails the booking; the frozen group price is what we accept and the deviation is recorded.
        var foreign=new ConfirmBookingUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences(),valid.departure(),r.participants(),
            new SuppliedRetailPrice("EUR",List.of(new SuppliedRetailPrice.Line(TicketCategory.GROUP,1,r.participants().lines().getFirst().groupSize(),100)),100,false),List.of(),Optional.empty());
        assertThat(handler.execute(foreign).getSuccess().orElseThrow().acceptedPrice().total()).isEqualTo(r.quote().total());
        assertThat(bookings.findByReservationId(ENV,r.id()).orElseThrow().snapshot().suppliedPrice().deviates()).isTrue();
        assertThat(handler.execute(new ReserveDepartureUseCase.Command(ChannelEnvironment.PRODUCTION,option(4).supplierProductId(),departure(AM),r.participants(),r.gygReferences())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.FORBIDDEN);
        assertThatThrownBy(()->configure(3,false)).hasMessageContaining("history");
        assertThat(available(4,AM)).isZero();
        configure(10,true);
        assertThat(option(10).configuration().inventory().poolId()).isEqualTo(option(4).configuration().inventory().poolId());
        assertThat(handler.execute(confirm(r)).getSuccess()).isPresent();
    }
    @Test void supplierWireUsesSavedGroupPriceAndVacanciesAndRejectsInvalidGroups() throws Exception {
        String id=option(4).supplierProductId().value();String start=OffsetDateTime.of(DATE,AM,departure(AM).offset()).toString();
        mvc.perform(get("/gyg-sandbox/1/get-availabilities").param("productId",id).param("fromDateTime",start).param("toDateTime",start))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.availabilities[0].vacancies").value(1)).andExpect(jsonPath("$.data.availabilities[0].pricesByCategory.retailPrices[0].price").value(34572));
        mvc.perform(post("/gyg-sandbox/1/reserve").contentType("application/json").content("{\"data\":{\"productId\":\""+id+"\",\"dateTime\":\""+start+"\",\"gygBookingReference\":\"WIRE\",\"bookingItems\":[{\"category\":\"GROUP\",\"count\":1,\"groupSize\":5}]}}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("INVALID_PARTICIPANTS_CONFIGURATION"));
        mvc.perform(get("/gyg-sandbox/1/get-availabilities").param("productId","unknown").param("fromDateTime",start).param("toDateTime",start))
            .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
        mvc.perform(get("/gyg-sandbox/1/products/"+id+"/pricing-categories"))
            .andExpect(jsonPath("$.data.pricingCategories[0].groupSizeMax").value(4))
            .andExpect(jsonPath("$.data.pricingCategories[0].price[0].price").value(34572));
    }
    @Test void privateResourceAllowanceIsSharedByEveryPackageAndDeparture() {
        prepare(2,DATE);
        tx.execute(s->{var pool=pools.find(ENV,option(4).configuration().inventory().poolId()).orElseThrow();
            pool.configure("Private services",new GygSeatLimit(GygSeatLimit.Mode.CAPPED,1),false,ACTOR,NOW);return pools.save(pool);});
        assertThat(available(4,AM)).isEqualTo(1);assertThat(available(12,PM)).isEqualTo(1);
        var r=handler.execute(reserveCommand(4,2,"GYG-CAPPED")).getSuccess().orElseThrow();
        assertThat(available(8,AM)).isZero();assertThat(available(8,PM)).isEqualTo(1);
        handler.execute(new ReleaseReservationUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences()));
        assertThat(available(12,AM)).isEqualTo(1);
    }
    @Test void groupPriceProtectsNonMonotonicCostsAndManagedMargin() {
        var policy=new RetailPricingPolicy.FromSource(Currency.EUR,new BigDecimal("10"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION);
        assertThat(PrivateGroupPrice.calculate(policy,List.of(money("300"),money("200")),new BigDecimal("30"))).isEqualTo(money("471.43"));
        var managed=new RetailPricingPolicy.Managed(Currency.EUR,List.of(new CategoryRetailPrice(TicketCategory.GROUP,money("350"),null)));
        assertThatThrownBy(()->PrivateGroupPrice.calculate(managed,List.of(money("300")),new BigDecimal("30"))).hasMessageContaining("highest package cost");
    }
    @Test void durableSandboxNotificationsUpdateAllSiblingOptionsWithoutRemoteCalls() {
        var r=handler.execute(reserveCommand(4,2,"GYG-NOTIFY")).getSuccess().orElseThrow();
        var properties=new com.example.demo.getyourguide.internal.config.GygProperties(null,null,null,null,null,null,null,null,null,null);
        var ledger=new JdbcAvailabilityPushLedger(store);
        var worker=new GygPushAvailabilityJob(new AvailabilityPushPlanner(ledger,products,pools,handler,manager,clock,365),
            new AvailabilityPushSender(ledger,new RecordingAvailabilityPushSink(store),properties,manager,clock,500));
        worker.run();worker.run();
        var jdbc=new JdbcTemplate(ds);
        for(var o:options) {
            var rows=jdbc.queryForList("select payload#>>'{0,vacancies}' as vacancies from gyg_sandbox_pushes where product_id=? order by id desc limit 1",o.supplierProductId().value());
            assertThat(rows).hasSize(1);assertThat(rows.getFirst().get("vacancies")).isEqualTo("0");
        }
        handler.execute(new ReleaseReservationUseCase.Command(ENV,r.reference(),r.option().supplierProductId(),r.gygReferences()));worker.run();
        assertThat(jdbc.queryForObject("select payload#>>'{0,vacancies}' from gyg_sandbox_pushes where product_id=? order by id desc limit 1",String.class,option(12).supplierProductId().value())).isEqualTo("1");
    }
    @Test void savedCategoryPricesRoundTripByEnvironmentOptionAndInstant() {
        var repository=new JdbcPreparedOptionDepartures(store);
        var d=new PreparedOptionDeparture(ENV,option(4).supplierProductId(),1,0,departure(AM),List.of(new CategoryRetailPrice(TicketCategory.ADULT,money("123.45"),null)),NOW,NOW.plusSeconds(86400),null);
        tx.executeWithoutResult(s->repository.save(d));
        assertThat(repository.find(ENV,d.supplierProductId(),d.start(),d.start())).containsExactly(d);
        assertThat(repository.find(ChannelEnvironment.PRODUCTION,d.supplierProductId(),d.start(),d.start())).isEmpty();
        assertThat(repository.find(ENV,option(8).supplierProductId(),d.start(),d.start())).isEmpty();
    }
    @Test void standardCancellationRestoresOnlyThePrivateDepartureResource(){
        var held=handler.execute(reserveCommand(4,3,"RELEASE-PRIVATE")).getSuccess().orElseThrow();
        var release=new ReleaseOptionReservation(reservations,pools,days,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        var c=new ReleaseReservationUseCase.Command(ENV,held.reference(),new GygReferences(held.gygReferences().bookingReference(),null));
        assertThat(release.execute(c).getSuccess().orElseThrow().state()).isEqualTo(com.example.demo.getyourguide.internal.domain.reservation.ReservationState.RELEASED);
        for(int size:List.of(4,8,12)){assertThat(available(size,AM)).isEqualTo(1);assertThat(available(size,PM)).isEqualTo(1);}
        assertThat(release.execute(c).getSuccess()).isPresent();assertThat(available(4,AM)).isEqualTo(1);
    }
    @Test void concurrentBookingAndCancellationCannotBothWin(){
        var held=handler.execute(reserveCommand(4,3,"BOOK-RELEASE-RACE")).getSuccess().orElseThrow();
        var release=new ReleaseOptionReservation(reservations,pools,days,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        try(var executor=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);
            var booked=executor.submit(()->{gate.await();return new ConfirmOptionBooking(reservations,bookings,pools,days,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager).execute(confirm(held));});
            var released=executor.submit(()->{gate.await();return release.execute(new ReleaseReservationUseCase.Command(ENV,held.reference(),held.gygReferences()));});gate.countDown();
            try{
                boolean bookingWon=booked.get(15,TimeUnit.SECONDS).getSuccess().isPresent();
                boolean releaseWon=released.get(15,TimeUnit.SECONDS).getSuccess().isPresent();
                assertThat(bookingWon).isNotEqualTo(releaseWon);assertThat(available(4,AM)).isEqualTo(bookingWon?0:1);
                assertThat(bookings.findByReservationId(ENV,held.id()).isPresent()).isEqualTo(bookingWon);
            }catch(Exception e){throw new AssertionError(e);}
        }
    }

    @Test void standardBookingConfirmsOneGroupResourceWithOneWholeGroupTicket(){
        var r=handler.execute(reserveCommand(4,3,"STANDARD-BOOK")).getSuccess().orElseThrow();
        var book=new ConfirmOptionBooking(reservations,bookings,pools,days,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        var b=book.execute(confirm(r)).getSuccess().orElseThrow();
        assertThat(b.tickets()).hasSize(1);assertThat(b.tickets().getFirst().category()).isEqualTo(TicketCategory.GROUP);
        assertThat(b.acceptedPrice().total()).isEqualTo(r.quote().total());assertThat(available(4,AM)).isZero();assertThat(available(8,AM)).isZero();assertThat(available(4,PM)).isEqualTo(1);
        clock.now=NOW.plusSeconds(4000);assertThat(book.execute(confirm(r)).getSuccess().orElseThrow()).isEqualTo(b);
    }

    @Test void standardCancellationRestoresOnlySelectedPrivateDepartureAcrossPackages(){
        var r=handler.execute(reserveCommand(4,3,"STANDARD-CANCEL")).getSuccess().orElseThrow();
        var seats=new SharedSeatClaimsHandler(pools,days,journal,clock);var b=new ConfirmOptionBooking(reservations,bookings,pools,days,seats,clock,manager).execute(confirm(r)).getSuccess().orElseThrow();
        var cancel=new CancelOptionBooking(bookings,pools,days,seats,clock,manager);var c=new CancelBookingUseCase.Command(ENV,b.reference(),b.option().supplierProductId(),b.gygReferences(),Optional.empty());
        assertThat(available(4,AM)).isZero();assertThat(available(8,AM)).isZero();assertThat(available(4,PM)).isEqualTo(1);
        assertThat(cancel.execute(c).getSuccess().orElseThrow().state()).isEqualTo(BookingState.CANCELLED);
        for(int max:List.of(4,8,12)){assertThat(available(max,AM)).isEqualTo(1);assertThat(available(max,PM)).isEqualTo(1);}
        assertThat(cancel.execute(c).getSuccess().orElseThrow().previousState()).isEqualTo(BookingState.CANCELLED);
    }

    @Test void standardPrivateDiscoveryUsesSavedGroupLimitsAndPreparedWholeGroupPrice(){
        tx.executeWithoutResult(status->{var p=products.findById(ENV,product.snapshot().id()).orElseThrow();p.editContent(new ProductContent(new com.example.demo.shared.domain.i18n.Translated<>(Map.of(com.example.demo.language.Language.ENGLISH,"Private boat")),null,List.of()),ACTOR,NOW);products.save(p);});
        var discovery=new DiscoverSavedSupplierProducts(products,new JdbcSupplierOptionCandidates(ds));
        var query=new DiscoverSupplierProductsUseCase.GetQuery(ENV,option(4).supplierProductId());
        var v=discovery.get(query).getSuccess().orElseThrow();assertThat(((TicketingPolicy.Group)v.option().configuration().orElseThrow().ticketing()).participantsPerGroup().maximum()).isEqualTo(4);
        var reader=new QuerySupplierReferencePrices(discovery,products,new JdbcPreparedOptionDepartures(new JdbcAggregateStore(ds)),offers,settings,clock);
        var quote=reader.execute(new QuerySupplierReferencePricesUseCase.Query(ENV,option(4).supplierProductId())).getSuccess().orElseThrow();
        assertThat(quote).hasSize(1);assertThat(quote.getFirst().category()).isEqualTo(TicketCategory.GROUP);assertThat(quote.getFirst().unitPrice()).isEqualTo(handler.referencePrice(option(4).supplierProductId()));
    }
    static Instant instant(Departure d){return OffsetDateTime.of(d.date(),d.startTime(),d.offset()).toInstant();}

    @Test @Tag("managed") void productionPackagesShareOneWholeResourceWithStableBookingsAndIndependentDepartures() {
        var seats=new SharedSeatClaimsHandler(pools,days,journal,clock);
        var r=standardReserve().execute(reserveCommand(4,2,"MANAGED-BOOK")).getSuccess().orElseThrow();
        assertThat(available(8,AM)).isZero();assertThat(available(12,PM)).isEqualTo(1);
        assertThat(r.quote().lines()).hasSize(1);
        var book=new ConfirmOptionBooking(reservations,bookings,pools,days,seats,clock,manager);
        var b=book.execute(confirm(r)).getSuccess().orElseThrow();
        assertThat(b.tickets()).hasSize(1);assertThat(b.tickets().getFirst().category()).isEqualTo(TicketCategory.GROUP);
        assertThat(book.execute(confirm(r)).getSuccess().orElseThrow()).isEqualTo(b);
        // A rescheduled replacement keeps the same remote reference, with a separate commitment.
        var replacement=standardReserve().execute(new ReserveDepartureUseCase.Command(ENV,option(4).supplierProductId(),departure(PM),r.participants(),r.gygReferences())).getSuccess().orElseThrow();
        var next=book.execute(confirm(replacement)).getSuccess().orElseThrow();
        assertThat(next.reference()).isNotEqualTo(b.reference());assertThat(available(4,PM)).isZero();
        var cancel=new CancelOptionBooking(bookings,pools,days,seats,clock,manager);
        var command=new CancelBookingUseCase.Command(ENV,b.reference(),b.option().supplierProductId(),b.gygReferences(),Optional.empty());
        assertThat(cancel.execute(command).getSuccess()).isPresent();assertThat(cancel.execute(command).getSuccess()).isPresent();
        assertThat(available(12,AM)).isEqualTo(1);assertThat(available(12,PM)).isZero();
    }

    @Test @Tag("managed") void concurrentProductionPackagesCannotClaimTheSamePrivateResource() throws Exception {
        try(var executor=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            var a=executor.submit(()->{gate.await();return standardReserve().execute(reserveCommand(4,2,"RACE-A"));});
            var b=executor.submit(()->{gate.await();return standardReserve().execute(reserveCommand(8,5,"RACE-B"));});gate.countDown();
            var results=List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
            assertThat(results.stream().filter(r->r.getSuccess().isPresent()).count()).isEqualTo(1);
            assertThat(results.stream().filter(r->r.getSuccess().isEmpty()).findFirst().orElseThrow().fold(x->null,Failure::kind)).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        }
        assertThat(available(12,AM)).isZero();assertThat(available(12,PM)).isEqualTo(1);
    }

    @Test @Tag("managed") void managedEditsProtectClaimsVersionsAndCommandReplay() {
        var command=managed(2,DATE);var prepared=tx.execute(s->admin.prepareManaged(command));
        var r=standardReserve().execute(reserveCommand(4,2,"EDIT-HOLD")).getSuccess().orElseThrow();
        var replayed=tx.execute(s->admin.prepareManaged(command));assertThat(replayed).isEqualTo(prepared);
        assertThat(available(12,AM)).isEqualTo(1);
        assertThatThrownBy(()->prepare(0,DATE)).hasMessageContaining("active holds and bookings");
        var stale=new PrivatePackageAdminUseCase.PrepareManaged(context(),product.snapshot().id(),originalId,product.version(),command.expectedInventoryVersion(),DATE,List.of(AM,PM),new PrivateResourceCapacity(3,12));
        assertThatThrownBy(()->tx.execute(s->admin.prepareManaged(stale))).isInstanceOf(GygRepositoryConflictException.class);
        var valid=managed(3,DATE);
        var topology=new PrivatePackageAdminUseCase.PrepareManaged(context(),valid.productId(),valid.optionId(),valid.expectedVersion(),valid.expectedInventoryVersion(),DATE,List.of(PM),valid.capacity());
        assertThatThrownBy(()->tx.execute(s->admin.prepareManaged(topology))).hasMessageContaining("Capacity topology");
        assertThat(available(12,AM)).isEqualTo(1);
        assertThat(reservations.findByReference(ENV,r.reference())).isPresent();
    }

    @Test @Tag("managed") void productionExpiryReleasesCapacityAndAllowsARepeatReservation() {
        var request=reserveCommand(8,5,"MANAGED-EXPIRY");
        var first=standardReserve().execute(request).getSuccess().orElseThrow();
        clock.now=NOW.plusSeconds(3601);
        var expiry=new ReservationExpiryHandler(reservations,pools,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        assertThat(expiry.execute(new ExpireHoldsUseCase.Command(ENV,new PageRequest(100,Optional.empty()))).getSuccess()).isPresent();
        assertThat(available(4,AM)).isEqualTo(1);
        var next=standardReserve().execute(request).getSuccess().orElseThrow();assertThat(next.reference()).isNotEqualTo(first.reference());
        var release=new ReleaseOptionReservation(reservations,pools,days,new SharedSeatClaimsHandler(pools,days,journal,clock),clock,manager);
        assertThat(release.execute(new ReleaseReservationUseCase.Command(ENV,next.reference(),next.gygReferences())).getSuccess()).isPresent();
        assertThat(available(12,AM)).isEqualTo(1);
    }

    @Test @Tag("managed") void productionManagedCapacityPersistsAndCannotBeOverwrittenBySourceRefresh() {
        var id=new InventoryDayId(ENV,GygInventoryPool.canonicalId(ENV,sourceId),DATE);
        var day=days.findById(id).orElseThrow();var snapshot=day.snapshot().source();
        assertThat(snapshot.origin()).isEqualTo(SourceSeatSnapshot.Origin.GYG_MANAGED);
        assertThat(snapshot.unit()).isEqualTo(CapacityUnit.GROUP);assertThat(snapshot.participantsPerUnit()).isEqualTo(12);
        var external=new SourceSeatSnapshot(ENV,sourceId,DATE,snapshot.zone(),snapshot.scope(),snapshot.revision()+1,NOW,NOW.plusSeconds(3600),SourceSeatSnapshot.Origin.LIVE,true,snapshot.startTimes(),snapshot.buckets());
        assertThatThrownBy(()->day.apply(external,sourceId)).hasMessageContaining("cannot overwrite");
        assertThatThrownBy(()->day.sourceUnavailable("Source is down")).hasMessageContaining("does not depend");
        assertThat(days.findById(id).orElseThrow().snapshot().source()).isEqualTo(snapshot);
        var source=org.mockito.Mockito.mock(SourceSeatAvailabilityGateway.class);
        var inventory=new InventoryAdminHandler(pools,days,products,source,journal,journal,clock,manager);
        assertThatThrownBy(()->inventory.refresh(new InventoryAdminUseCase.Refresh(context(),id.poolId(),DATE))).hasMessageContaining("Private resources");
        org.mockito.Mockito.verifyNoInteractions(source);
    }

    @Test @Tag("managed") void productionPushCarriesGroupPricesAndVacanciesForEverySibling() {
        standardReserve().execute(reserveCommand(4,2,"MANAGED-PUSH")).getSuccess().orElseThrow();
        var ledger=new JdbcAvailabilityPushLedger(store);
        var received=new HashMap<String,List<com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies>>();
        var properties=new GygProperties(null,null,null,null,null,null,null,null,null,null);
        var worker=new GygPushAvailabilityJob(new AvailabilityPushPlanner(ledger,products,pools,standardAvailability(),manager,clock,365),
            new AvailabilityPushSender(ledger,(env,id,slots)->{assertThat(env).isEqualTo(ENV);received.put(id,slots);},properties,manager,clock,500));
        worker.run();
        assertThat(received.keySet()).containsExactlyInAnyOrderElementsOf(options.stream().map(o->o.supplierProductId().value()).toList());
        for(var slots:received.values()) {
            var morning=slots.stream().filter(s->s.dateTime().toInstant().equals(instant(departure(AM)))).findFirst().orElseThrow();
            assertThat(morning.vacancies()).isZero();assertThat(morning.retailPrices()).hasSize(1);
            assertThat(morning.retailPrices().getFirst().category()).isEqualTo("GROUP");
        }
    }
    static class MutableClock extends Clock { Instant now=NOW;public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return this;}public Instant instant(){return now;} }
}
