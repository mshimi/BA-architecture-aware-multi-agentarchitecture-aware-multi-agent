package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.time.*;
import java.util.*;
import java.math.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class SavedOptionAvailabilityTest {
    static final ChannelEnvironment ENV=ChannelEnvironment.SANDBOX;
    static final Instant NOW=Instant.parse("2026-09-13T10:00:00Z");
    static final LocalDate OCT=LocalDate.of(2026,10,31),NOV=LocalDate.of(2026,11,3);
    static final LocalTime AM=LocalTime.of(4,30),PM=LocalTime.of(10,30);
    final UUID source=UUID.randomUUID(),actor=UUID.randomUUID();
    final GygProductRepository products=mock(GygProductRepository.class);
    final GygInventoryPoolRepository pools=mock(GygInventoryPoolRepository.class);
    final GygInventoryDayRepository days=mock(GygInventoryDayRepository.class);
    final GygConfigurationRepository settings=mock(GygConfigurationRepository.class);
    final PreparedOptionDepartureRepository prices=mock(PreparedOptionDepartureRepository.class);
    final OptionNetQuoteGateway quotes=mock(OptionNetQuoteGateway.class);
    final OptionPricingSourceGateway profiles=mock(OptionPricingSourceGateway.class);
    final PreparedPrivateDepartureRepository privateHandler=mock(PreparedPrivateDepartureRepository.class);
    final List<PreparedOptionDeparture> saved=new ArrayList<>();
    final Map<LocalDate,GygInventoryDay> inventory=new HashMap<>();
    GygProduct product;GygInventoryPool pool;QueryOptionAvailability handler;PrepareSharedAvailability preparation;
    Money money(String amount){return new Money(new BigDecimal(amount),Currency.USD);}
    GygOption.State option(){return product.snapshot().options().getFirst();}
    @BeforeEach void setup(){
        pool=GygInventoryPool.create(ENV,source,"Cairo",actor,NOW);
        pool.configure("Cairo",new GygSeatLimit(GygSeatLimit.Mode.CAPPED,10),false,actor,NOW);
        product=GygProduct.createDraft(UUID.randomUUID(),ENV,ProductContent.empty(),List.of(
            new GygProduct.DraftOption(new ExcursionMapping(source,new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),actor,NOW);
        var id=option().id();
        product.configureOptionAttendance(id,new Attendance.MeetingPoint("Marina"),actor,NOW);
        product.configureOptionSchedule(id,new OptionSchedulePolicy.InheritSourceDepartures(),actor,NOW);
        product.configureOptionPricing(id,new RetailPricingPolicy.FromSource(Currency.USD,new BigDecimal("10"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION),actor,NOW);
        product.configureOptionTicketing(id,new TicketingPolicy.Individual(List.of(
            new CategoryDefinition(TicketCategory.ADULT,new AgeRange(13,120),new QuantityRange(0,20),SourceFare.ADULT),
            new CategoryDefinition(TicketCategory.CHILD,new AgeRange(8,12),new QuantityRange(0,20),SourceFare.CHILD_BY_AGE)),new QuantityRange(1,20)),actor,NOW);
        product.bindOptionInventory(id,new InventoryBinding(pool.snapshot().id(),CapacityUnit.PERSON,CapacityConsumption.PER_PARTICIPANT),actor,NOW);
        for(var date:List.of(OCT,NOV)){
            var day=GygInventoryDay.create(new InventoryDayId(ENV,pool.snapshot().id(),date));
            day.apply(new SourceSeatSnapshot(ENV,source,date,ZoneId.of("Africa/Cairo"),SourceSeatSnapshot.Scope.DAY_POOL,1,NOW,NOW.plusSeconds(86400),SourceSeatSnapshot.Origin.FAKE,true,List.of(AM,PM),Map.of("DAY",new SourceSeatSnapshot.Seats(20,3))),source);
            inventory.put(date,day);
        }
        when(products.findBySupplierProductId(ENV,option().supplierProductId())).thenAnswer(i->Optional.of(product));
        when(products.findByExcursionId(eq(ENV),eq(source),anyInt())).thenAnswer(i->List.of(product));
        when(pools.find(ENV,pool.snapshot().id())).thenReturn(Optional.of(pool));
        when(days.findById(any())).thenAnswer(i->Optional.ofNullable(inventory.get(((InventoryDayId)i.getArgument(0)).date())));
        when(days.findByPool(eq(ENV),eq(pool.snapshot().id()),any(),any(),anyInt())).thenAnswer(i->inventory.values().stream().filter(d->!d.snapshot().id().date().isBefore(i.getArgument(2))&&!d.snapshot().id().date().isAfter(i.getArgument(3))).toList());
        when(settings.find(ENV)).thenReturn(Optional.of(new GygConfiguration(ENV,0,new BigDecimal("30"),24,actor,NOW)));
        when(profiles.find(source)).thenReturn(Optional.of(new OptionPricingSourceGateway.Source(Currency.USD,false,8,true,1,20,List.of())));
        when(quotes.quote(any(),any(),any(),anyInt(),anyList())).thenAnswer(i->{
            LocalDate date=i.getArgument(1);int adults=i.getArgument(3);List<Integer> ages=i.getArgument(4);
            var adult=money(date.equals(OCT)?"79":"90");var child=adult.percentage(70);var lines=new ArrayList<PreviewPriceCalculation.NetLine>();
            if(adults>0)lines.add(new PreviewPriceCalculation.NetLine("Adult",adults,adult,money("0")));
            for(int age:ages)lines.add(new PreviewPriceCalculation.NetLine("Child age "+age,1,child,money("0")));
            return Result.success(new OptionNetQuoteGateway.Quote("Africa/Cairo",false,source,source,adult.multiply(adults).add(child.multiply(ages.size())),money("0"),lines));
        });
        doAnswer(i->{PreparedOptionDeparture d=i.getArgument(0);saved.removeIf(p->p.start().equals(d.start())&&p.supplierProductId().equals(d.supplierProductId()));saved.add(d);return null;}).when(prices).save(any());
        when(prices.find(eq(ENV),eq(option().supplierProductId()),any(),any())).thenAnswer(i->saved.stream().filter(d->!d.start().isBefore(i.getArgument(2))&&!d.start().isAfter(i.getArgument(3))).sorted(Comparator.comparing(PreparedOptionDeparture::start)).toList());
        var clock=Clock.fixed(NOW,ZoneOffset.UTC);
        preparation=new PrepareSharedAvailability(products,pools,days,settings,quotes,profiles,prices,clock);
        handler=new QueryOptionAvailability(products,pools,days,prices,settings,privateHandler,clock);
    }
    QueryAvailabilityUseCase.Query query(){return new QueryAvailabilityUseCase.Query(ENV,option().supplierProductId(),OCT.atStartOfDay().atOffset(ZoneOffset.UTC),NOV.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));}
    void prepare(){preparation.prepare(ENV,pool.snapshot().id(),OCT);preparation.prepare(ENV,pool.snapshot().id(),NOV);}
    @Test void preparationCachesProfilesAcrossDatesAndSecondRunIsNoop(){
        var run=new PrepareSharedAvailability.Run();var changes=mock(InventoryChanges.class);preparation.setChanges(changes);
        assertThat(preparation.prepare(ENV,pool.snapshot().id(),OCT,run)).isEqualTo(2);
        assertThat(preparation.prepare(ENV,pool.snapshot().id(),NOV,run)).isEqualTo(2);
        verify(profiles,times(1)).find(source);
        assertThat(saved).allSatisfy(row->{assertThat(row.sourceRevision()).isEqualTo(1L);assertThat(row.validUntil()).isEqualTo(NOW.plus(Duration.ofDays(7)));});
        clearInvocations(profiles,quotes,changes);prepare();verifyNoInteractions(profiles,quotes,changes);
    }
    @Test void returnsOnlyTheRequestedOptionWithSeasonalAdultAndChildPrices(){
        prepare();clearInvocations(quotes,profiles);
        var result=handler.execute(query()).getSuccess().orElseThrow();
        assertThat(result.supplierProductId()).isEqualTo(option().supplierProductId());assertThat(result.occurrences()).hasSize(4);
        assertThat(result.occurrences().getFirst().retailPrices().stream().map(p->p.unitPrice().amount())).containsExactly(new BigDecimal("124.15"),new BigDecimal("86.90"));
        assertThat(result.occurrences().getLast().retailPrices().stream().map(p->p.unitPrice().amount())).containsExactly(new BigDecimal("141.43"),new BigDecimal("99.00"));
        assertThat(result.occurrences()).allMatch(o->o.vacancies().orElseThrow()==10&&o.cutoff().orElseThrow().toHours()==24);
        verifyNoInteractions(quotes,profiles,privateHandler);
    }
    @Test void subtractsActiveHoldsFromSharedDayPoolAndKeepsSoldOutSlots(){
        prepare();inventory.get(OCT).hold(UUID.randomUUID(),AM,10,NOW.plusSeconds(3600),pool.snapshot().limit(),false,NOW);
        var rows=handler.execute(query()).getSuccess().orElseThrow().occurrences();
        assertThat(rows).hasSize(4);assertThat(rows.get(0).vacancies()).contains(0);assertThat(rows.get(1).vacancies()).contains(0);assertThat(rows.get(2).vacancies()).contains(10);
    }
    @Test void intervalIsInclusiveAndComparesInstantsAcrossOffsets(){
        prepare();var start=saved.getFirst().start().atOffset(ZoneOffset.UTC);
        var result=handler.execute(new QueryAvailabilityUseCase.Query(ENV,option().supplierProductId(),start,start.withOffsetSameInstant(ZoneOffset.ofHours(-4)))).getSuccess().orElseThrow();
        assertThat(result.occurrences()).hasSize(1);
    }
    @Test void unpreparedDatesAndChangedConfigurationYieldNoDeparturesInsteadOfFailing(){
        // GetYourGuide reads an absent departure as not offered; an error would count against the integration and take the option offline.
        assertThat(handler.execute(query()).getSuccess().orElseThrow().occurrences()).isEmpty();
        prepare();when(settings.find(ENV)).thenReturn(Optional.of(new GygConfiguration(ENV,1,new BigDecimal("35"),24,actor,NOW)));
        assertThat(handler.execute(query()).getSuccess().orElseThrow().occurrences()).isEmpty();
    }
    @Test void aDateWithoutPreparedPricesIsAbsentWhileOtherDatesStillAnswer(){
        preparation.prepare(ENV,pool.snapshot().id(),OCT);
        var rows=handler.execute(query()).getSuccess().orElseThrow().occurrences();
        assertThat(rows).hasSize(2).allMatch(o->o.departure().date().equals(OCT)&&o.vacancies().orElseThrow()==10);
    }
    @Test void unknownParentAndCrossEnvironmentIdsAreNotProducts(){
        for(var q:List.of(new QueryAvailabilityUseCase.Query(ENV,new SupplierProductId(product.snapshot().id().toString()),query().fromInclusive(),query().toInclusive()),new QueryAvailabilityUseCase.Query(ChannelEnvironment.PRODUCTION,option().supplierProductId(),query().fromInclusive(),query().toInclusive())))
            assertThat(handler.execute(q).fold(x->null,UseCaseContract.Failure::kind)).isEqualTo(UseCaseContract.FailureKind.NOT_FOUND);
    }
    @Test void returnsEmptyForUnloadedRangeAndRejectsReversedOrOversizedRange(){
        var from=query().fromInclusive().plusYears(1);
        assertThat(handler.execute(new QueryAvailabilityUseCase.Query(ENV,option().supplierProductId(),from,from.plusDays(1))).getSuccess().orElseThrow().occurrences()).isEmpty();
        assertThat(handler.execute(new QueryAvailabilityUseCase.Query(ENV,option().supplierProductId(),from,from.minusSeconds(1))).getSuccess()).isEmpty();
        assertThat(handler.execute(new QueryAvailabilityUseCase.Query(ENV,option().supplierProductId(),from,from.plusDays(401))).getSuccess()).isEmpty();
    }
    @Test void sourceFailureDoesNotPrepareAnInventedPrice(){
        doReturn(Result.failure(new OptionNetQuoteGateway.Failure("UNAVAILABLE","Catalog price unavailable"))).when(quotes).quote(any(),any(),any(),anyInt(),anyList());
        assertThatThrownBy(()->prepare()).hasMessageContaining("Catalog price unavailable");assertThat(saved).isEmpty();
    }
    @Test void pauseReturnsZeroInsteadOfRemovingDepartures(){
        prepare();pool.configure("Cairo",pool.snapshot().limit(),true,actor,NOW);
        assertThat(handler.execute(query()).getSuccess().orElseThrow().occurrences()).hasSize(4).allMatch(o->o.vacancies().orElseThrow()==0);
    }
    @Test void expiredPricesAndCapacityReturnZero(){
        prepare();
        handler=new QueryOptionAvailability(products,pools,days,prices,settings,privateHandler,Clock.fixed(NOW.plusSeconds(86401),ZoneOffset.UTC));
        assertThat(handler.execute(query()).getSuccess().orElseThrow().occurrences()).hasSize(4).allMatch(o->o.vacancies().orElseThrow()==0);
    }
    @Test void cutoffClosesAnOtherwiseFreshDeparture(){
        prepare();
        // Move the cutoff, keeping source facts and prepared prices fresh.
        when(settings.find(ENV)).thenReturn(Optional.of(new GygConfiguration(ENV,0,new BigDecimal("30"),2000,actor,NOW)));
        assertThat(handler.execute(query()).getSuccess().orElseThrow().occurrences()).hasSize(4).allMatch(o->o.vacancies().orElseThrow()==0);
    }
}
