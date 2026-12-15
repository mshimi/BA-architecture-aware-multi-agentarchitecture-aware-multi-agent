package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
/** Admin preparation only. Runtime supplier calls consume the saved departure quote, never an admin JWT. */
@Service
public class PrivatePackagePricing {
    private final OptionNetQuoteGateway quotes;
    private final OptionPricingSourceGateway sources;
    public PrivatePackagePricing(OptionNetQuoteGateway quotes,OptionPricingSourceGateway sources) { this.quotes=quotes;this.sources=sources; }
    public record Priced(OptionNetQuoteGateway.Quote source,Money highestCost,Money selling) {}
    public Priced calculate(GygOption.State option,LocalDate date,LocalTime time,BigDecimal commission) {
        var pack=Objects.requireNonNull(option.mapping().privatePackage(),"Configure the private package first");
        var profile=sources.find(option.mapping().excursionId()).orElseThrow();
        if(!profile.groupCosting() || profile.minimumParticipants()==null || profile.minimumParticipants()!=1
            || profile.maximumParticipants()==null || pack.maximumParticipants()>profile.maximumParticipants())
            throw new IllegalArgumentException("Private package no longer fits the source participant limits");
        // Catalog private excursion cost is age-independent. Source child transfer percentages may differ;
        // the most expensive transfer age is enough because transfer costs add independently per person.
        Integer costlyAge=null;int percentage=100;
        if(profile.childrenAllowed() && profile.childPolicies()!=null) for(var p:profile.childPolicies())
            if(p.usage().equals("TRANSFER")||p.usage().equals("BOTH")) for(var b:p.bands())
                if(b.percentage()>percentage && b.ageTo()>=Objects.requireNonNullElse(profile.minimumAge(),0)) {
                    percentage=b.percentage();costlyAge=Math.max(b.ageFrom(),Objects.requireNonNullElse(profile.minimumAge(),0));
                }
        var costs=new ArrayList<Money>();OptionNetQuoteGateway.Quote reference=null;
        for(int n=1;n<=pack.maximumParticipants();n++) {
            var q=quotes.quote(option.mapping(),date,time,costlyAge==null?n:0,costlyAge==null?List.of():Collections.nCopies(n,costlyAge))
                .fold(x->x,f->{throw new IllegalArgumentException(f.message());});
            if(q.onRequest()) throw new IllegalArgumentException("On-request source cannot promise an instant private booking");
            if(reference!=null && (!Objects.equals(reference.priceRuleId(),q.priceRuleId()) || !reference.zoneId().equals(q.zoneId())))
                throw new IllegalArgumentException("Source price changed during preparation; retry");
            reference=q;costs.add(q.excursionNet().add(q.transferNet()));
        }
        Money highest=costs.stream().max(Comparator.comparing(Money::amount)).orElseThrow();
        return new Priced(reference,highest,PrivateGroupPrice.calculate(option.configuration().pricing(),costs,commission));
    }
}
