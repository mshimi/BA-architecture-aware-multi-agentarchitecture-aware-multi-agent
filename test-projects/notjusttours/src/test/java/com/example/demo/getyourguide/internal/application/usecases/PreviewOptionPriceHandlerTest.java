package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.OptionNetQuoteGateway;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.math.*;import java.time.*;import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;

class PreviewOptionPriceHandlerTest {
    final UUID actor=UUID.randomUUID();final Instant now=Instant.parse("2026-09-09T12:00:00Z");
    GygProductRepository products;OptionNetQuoteGateway source;GygProduct product;UUID option;PreviewOptionPriceHandler handler;
    Money money(String v){return new Money(new BigDecimal(v),Currency.EUR);}
    @BeforeEach void setup() {
        products=mock(GygProductRepository.class);source=mock(OptionNetQuoteGateway.class);
        var draft=GygProduct.createDraft(UUID.randomUUID(),ChannelEnvironment.SANDBOX,ProductContent.empty(),List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),actor,now);
        option=draft.snapshot().options().getFirst().id();
        draft.configureOptionSchedule(option,new RestrictSourceDepartures(Set.of(LocalTime.of(8,0),LocalTime.of(14,0)),List.of(new DateRange(LocalDate.of(2026,10,1),LocalDate.of(2026,10,31)))),actor,now);
        draft.configureOptionPricing(option,new RetailPricingPolicy.FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION),actor,now);
        product=GygProduct.restore(draft.snapshot(),2);when(products.findById(ChannelEnvironment.SANDBOX,product.snapshot().id())).thenReturn(Optional.of(product));
        handler=new PreviewOptionPriceHandler(products,source,Clock.fixed(now,ZoneOffset.UTC),testConfiguration(),mock(PrivatePackagePricing.class));
        when(source.quote(any(),any(),any(),anyInt(),any())).thenReturn(Result.success(net("Africa/Cairo")));
    }
    OptionNetQuoteGateway.Quote net(String zone){return new OptionNetQuoteGateway.Quote(zone,true,UUID.randomUUID(),UUID.randomUUID(),money("20"),money("14"),List.of(new PreviewPriceCalculation.NetLine("Adult",2,money("10"),money("7"))));}
    PreviewOptionPriceUseCase.Query query(long version,LocalDate date,LocalTime time){return new PreviewOptionPriceUseCase.Query(new AdminContext(ChannelEnvironment.SANDBOX,actor,Optional.empty()),product.snapshot().id(),option,version,date,time,2,List.of(),List.of());}
    @Test void previewReturnsExactBreakdownOffsetVersionAndNeverWrites() {
        var before=product.snapshot();var result=handler.execute(query(2,LocalDate.of(2026,10,1),LocalTime.of(8,0))).getSuccess().orElseThrow();
        assertThat(result.sellingTotal()).isEqualTo("51.00");assertThat(result.completeNet()).isEqualTo("34.00");assertThat(result.departure().getOffset()).isEqualTo(ZoneOffset.ofHours(3));
        assertThat(result.notices()).anyMatch(n->n.contains("supplier confirmation"));assertThat(product.snapshot()).isEqualTo(before);
        verify(products,never()).save(any());verify(products,never()).findByIdForUpdate(any(),any());
    }
    @Test void staleVersionsAndRestrictedDatesOrTimesFailBeforeSourceCall() {
        assertThat(handler.execute(query(1,LocalDate.of(2026,10,1),LocalTime.of(8,0))).fold(x->null,Failure::kind)).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(handler.execute(query(2,LocalDate.of(2026,11,1),LocalTime.of(8,0))).fold(x->null,Failure::kind)).isEqualTo(FailureKind.UNSUPPORTED_DEPARTURE);
        assertThat(handler.execute(query(2,LocalDate.of(2026,10,1),LocalTime.NOON)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.UNSUPPORTED_DEPARTURE);verifyNoInteractions(source);
    }
    @Test void sourceFailureHasReasonAndOutageDoesNotBecomeZeroOrSoldOut() {
        when(source.quote(any(),any(),any(),anyInt(),any())).thenReturn(Result.failure(new OptionNetQuoteGateway.Failure("NO_PRICE","No rate for this date")));
        var result=handler.execute(query(2,LocalDate.of(2026,10,1),LocalTime.of(8,0)));
        assertThat(result.fold(x->null,Failure::kind)).isEqualTo(FailureKind.PRICE_UNAVAILABLE);
        when(source.quote(any(),any(),any(),anyInt(),any())).thenThrow(new IllegalStateException("source offline"));
        assertThatThrownBy(()->handler.execute(query(2,LocalDate.of(2026,10,1),LocalTime.of(8,0)))).isInstanceOf(IllegalStateException.class);
    }
    @Test void missingProductAndInvalidPartyDoNotQuote() {
        when(products.findById(any(),any())).thenReturn(Optional.empty());assertThat(handler.execute(query(2,LocalDate.of(2026,10,1),LocalTime.of(8,0))).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        var q=query(2,LocalDate.of(2026,10,1),LocalTime.of(8,0));
        assertThat(handler.execute(new PreviewOptionPriceUseCase.Query(q.context(),q.productId(),q.optionId(),2,q.date(),q.time(),0,List.of(),List.of())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);verifyNoInteractions(source);
    }

    private static com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository testConfiguration() {
        return new com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository() {
            public java.util.Optional<com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration> find(com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment env) {
                return java.util.Optional.of(new com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration(env,0,new java.math.BigDecimal("20"),0,java.util.UUID.randomUUID(),java.time.Instant.now()));
            }
            public com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration save(com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration c,long v) { throw new UnsupportedOperationException(); }
        };
    }
}
