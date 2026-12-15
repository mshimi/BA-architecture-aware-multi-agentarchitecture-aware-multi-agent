package com.example.demo.catalog.internal.application;

import com.example.demo.catalog.ChannelNetPricePreview;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.BookingQuoteUseCase;
import com.example.demo.catalog.internal.domain.commercials.*;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
class ChannelNetPricePreviewAdapter implements ChannelNetPricePreview {
    private final BookingQuoteUseCase quotes;
    private final Clock clock;
    ChannelNetPricePreviewAdapter(BookingQuoteUseCase quotes, Clock clock) { this.quotes=quotes;this.clock=clock; }
    public Result<Quote,Failure> preview(Request request) {
        try {
            var booking = new BookingRequest(request.date(),BusinessTime.today(clock),
                    request.time().format(DateTimeFormatter.ofPattern("HH:mm")),new Party(request.adults(),request.childAges()),request.pickupAreaId());
            return quotes.execute(BookingQuoteUseCase.Command.of(request.excursionId(),booking,true))
                    .fold(q -> map(q,request), failure -> Result.failure(new Failure("SOURCE_PRICE_UNAVAILABLE",failure.getMessage())));
        } catch (BookingQuotationException unavailable) {
            return Result.failure(new Failure(unavailable.getClass().getSimpleName(),unavailable.getMessage()));
        }
    }
    /** Reuses the resolved catalog transfer policy instead of proportionally scaling rounded child prices. */
    static Result<Quote,Failure> map(BookingQuote q,Request request) {
        var zero=Money.zero(q.currency());
        if(request.pickupAreaId()!=null && (q.transfer()==null || !q.transfer().available()))
            return Result.failure(new Failure("PICKUP_UNAVAILABLE","The selected pickup area is no longer covered"));
        var unit=q.transfer()==null?zero:q.transfer().perPerson();
        if(request.pickupUnitOverride()!=null) {
            if(request.pickupAreaId()==null || request.pickupUnitOverride().currency()!=q.currency() || request.pickupUnitOverride().isNegative())
                throw new IllegalArgumentException("Pickup override needs a covered area and a nonnegative amount in source currency");
            unit=request.pickupUnitOverride();
        }
        var transferChildren=new ArrayList<Money>();
        var transferTotal=unit.multiply(request.adults());
        for(int age:request.childAges()) {
            var policy=q.transfer()==null?null:q.transfer().childrenPolicy();
            var band=policy==null?Optional.<com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand>empty():policy.bandFor(age);
            var child=band.isPresent()?unit.percentage(band.get().percentage()):unit;
            transferChildren.add(child);transferTotal=transferTotal.add(child);
        }
        var units=new ArrayList<Unit>();
        if(q.adultNet()==null) units.add(new Unit("Whole private party",1,q.net(),transferTotal));
        else {
            if(request.adults()>0) units.add(new Unit("Adult",request.adults(),q.adultNet(),unit));
            for(int i=0;i<q.childFares().size();i++) units.add(new Unit("Child age "+q.childFares().get(i).age(),1,q.childFares().get(i).net(),transferChildren.get(i)));
        }
        return Result.success(new Quote(q.excursionId(),q.zone().getId(),q.confirmationMode().name().equals("ON_REQUEST"),
                q.scheduleId(),q.priceRuleId(),q.net(),transferTotal,units));
    }
}
