package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.shared.domain.money.Money;
import java.util.*;

/** Pure sample-price arithmetic. Individual units are rounded before multiplying quantities; private NET stays one whole-party unit. */
public final class PreviewPriceCalculation {
    private PreviewPriceCalculation() {}
    public record NetLine(String label,int quantity,Money excursionNet,Money transferNet) {}
    public record Quantity(TicketCategory category,int count) {}
    public record Line(String label,int quantity,Money unitPrice,Money total) {}
    public record Quote(List<Line> lines,Money total) { public Quote { lines=List.copyOf(lines); } }
    public static Quote calculate(RetailPricingPolicy policy,List<NetLine> source,List<Quantity> quantities,int participants) {
        return calculate(policy,source,quantities,participants,null);
    }
    public static Quote calculate(RetailPricingPolicy policy,List<NetLine> source,List<Quantity> quantities,int participants,java.math.BigDecimal commission) {
        PricingValidation.validate(policy);
        var lines=new ArrayList<Line>();
        if(policy instanceof RetailPricingPolicy.FromSource derived) {
            if(quantities!=null && !quantities.isEmpty())throw new IllegalArgumentException("Source pricing uses the sample source party; managed quantities must be empty");
            for(var line:source) {
                if(line.quantity()<1)throw new IllegalArgumentException("Source quantities must be positive");
                var cost=line.excursionNet().add(line.transferNet());
                var unit=commission==null ? derived.applyTo(cost) : derived.applyTo(cost,commission);
                lines.add(new Line(line.label(),line.quantity(),unit,unit.multiply(line.quantity())));
            }
        } else if(policy instanceof RetailPricingPolicy.Managed managed) {
            if(quantities==null || quantities.isEmpty() || quantities.size()>10)throw new IllegalArgumentException("Enter managed ticket quantities");
            var seen=new HashSet<TicketCategory>();
            long totalCount=0;
            for(var quantity:quantities) {
                if(quantity==null || quantity.category()==null || quantity.count()<1 || quantity.count()>100 || !seen.add(quantity.category()))
                    throw new IllegalArgumentException("Use distinct managed categories with quantities from 1 to 100");
                var price=managed.prices().stream().filter(p->p.category()==quantity.category()).findFirst()
                        .orElseThrow(()->new IllegalArgumentException("No managed price for "+quantity.category()));
                lines.add(new Line(quantity.category().name(),quantity.count(),price.unitPrice(),price.unitPrice().multiply(quantity.count())));
                totalCount+=quantity.count();
            }
            if(seen.contains(TicketCategory.GROUP)) {
                if(totalCount!=1 || seen.size()!=1)throw new IllegalArgumentException("Preview one private group booking at a time");
            } else if(totalCount!=participants)throw new IllegalArgumentException("Managed ticket quantities must equal the sample party size");
        }
        if(lines.isEmpty())throw new IllegalArgumentException("No prices resolved for this party");
        var total=Money.zero(lines.getFirst().unitPrice().currency());
        for(var line:lines)total=total.add(line.total());
        return new Quote(lines,total);
    }
}
