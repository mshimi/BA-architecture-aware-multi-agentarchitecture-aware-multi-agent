package com.example.demo.catalog.internal.application;
import com.example.demo.catalog.ChannelNetPricePreview;
import com.example.demo.catalog.internal.domain.commercials.*;
import com.example.demo.catalog.internal.domain.excursion.children.*;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.BookingQuoteUseCase;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.math.*;import java.time.*;import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;

class ChannelNetPricePreviewAdapterTest {
    Money money(String v){return new Money(new BigDecimal(v),Currency.EUR);}
    BookingQuote quote(boolean group) {
        var q=mock(BookingQuote.class);when(q.currency()).thenReturn(Currency.EUR);when(q.zone()).thenReturn(ZoneId.of("Africa/Cairo"));
        when(q.confirmationMode()).thenReturn(ConfirmationMode.ON_REQUEST);when(q.net()).thenReturn(money(group?"100":"50"));
        when(q.adultNet()).thenReturn(group?null:money("20"));
        var policy=ChildrenPolicy.create("Transfer children",ChildrenPolicyUsage.TRANSFER,List.of(new ChildAgeBand("Child",0,11,50,0)));
        when(q.transfer()).thenReturn(BookingQuote.Transfer.priced(UUID.randomUUID(),money("0"),List.of(),money("0"),policy,30,60));
        when(q.childFares()).thenReturn(List.of(new BookingQuote.ChildFare(5,null,money("10"))));return q;
    }
    ChannelNetPricePreview.Request request(){return new ChannelNetPricePreview.Request(UUID.randomUUID(),LocalDate.of(2026,10,1),LocalTime.of(8,0),2,List.of(5),UUID.randomUUID(),money("70"));}
    @Test void groupedOverrideRecalculatesChildDiscountEvenWhenOriginalTransferWasZero() {
        var out=ChannelNetPricePreviewAdapter.map(quote(false),request()).getSuccess().orElseThrow();
        assertThat(out.transferNet()).isEqualTo(money("175"));
        assertThat(out.units().getFirst().transferNet()).isEqualTo(money("70"));
        assertThat(out.units().getLast().transferNet()).isEqualTo(money("35"));assertThat(out.onRequest()).isTrue();
    }
    @Test void privatePriceRemainsWholePartyWithTransferOnce() {
        var out=ChannelNetPricePreviewAdapter.map(quote(true),request()).getSuccess().orElseThrow();
        assertThat(out.units()).hasSize(1);assertThat(out.units().getFirst().quantity()).isEqualTo(1);
        assertThat(out.units().getFirst().excursionNet()).isEqualTo(money("100"));assertThat(out.transferNet()).isEqualTo(money("175"));
    }
    @Test void uncoveredPickupReturnsFailureAndExistingBookingFailureIsPreserved() {
        var q=quote(false);when(q.transfer()).thenReturn(BookingQuote.Transfer.unavailable(UUID.randomUUID()));
        assertThat(ChannelNetPricePreviewAdapter.map(q,request()).isFailure()).isTrue();
        var useCase=mock(BookingQuoteUseCase.class);when(useCase.execute(any())).thenThrow(new BookingQuotationException.StopSaled(LocalDate.of(2026,10,1),"08:00"));
        var adapter=new ChannelNetPricePreviewAdapter(useCase,Clock.systemUTC());
        var sample=request();assertThat(adapter.preview(sample).fold(x->"ok",ChannelNetPricePreview.Failure::code)).isEqualTo("StopSaled");
        var capture=org.mockito.ArgumentCaptor.forClass(BookingQuoteUseCase.Command.class);verify(useCase).execute(capture.capture());
        assertThat(capture.getValue().ignorePublished()).isTrue();assertThat(capture.getValue().request().pickupAreaId()).isEqualTo(sample.pickupAreaId());
    }
}
