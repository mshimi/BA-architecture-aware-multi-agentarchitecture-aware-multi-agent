package com.example.demo.getyourguide.internal.domain.product;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.util.*;
/** Invariants for explicit draft ticket and cancellation configuration; no source module dependencies. */
public final class OptionRulesValidation {
    private OptionRulesValidation() {}
    public static void range(QuantityRange r,int minimum) {
        if(r==null || r.minimum()<minimum || (r.maximum()!=null && r.maximum()<r.minimum()))
            throw new IllegalArgumentException("Use ordered quantity limits from "+minimum);
    }
    public static void ticketing(TicketingPolicy p,RetailPricingPolicy pricing) {
        if(p==null) throw new IllegalArgumentException("Ticket policy is required");
        Set<TicketCategory> categories=new HashSet<>();
        if(p instanceof TicketingPolicy.Individual individual) {
            range(individual.participantsPerBooking(),1);
            if(individual.categories().isEmpty() || individual.categories().size()>10) throw new IllegalArgumentException("Choose 1 to 10 ticket categories");
            long minima=0;long maxima=0;
            for(var c:individual.categories()) {
                if(c==null || c.category()==null || c.category()==TicketCategory.GROUP || c.category()==TicketCategory.COLLECTIVE || !categories.add(c.category()))
                    throw new IllegalArgumentException("Choose distinct individual ticket categories");
                range(c.ticketsPerBooking(),0); minima+=c.ticketsPerBooking().minimum();maxima+=c.ticketsPerBooking().maximum()==null?Integer.MAX_VALUE:c.ticketsPerBooking().maximum();
                if(Integer.valueOf(0).equals(c.ticketsPerBooking().maximum()) || (individual.participantsPerBooking().maximum()!=null && (c.ticketsPerBooking().maximum()==null || c.ticketsPerBooking().maximum()>individual.participantsPerBooking().maximum()))) throw new IllegalArgumentException("Category ticket limits must fit the total participant limit");
                var ages=c.ages();
                if(ages==null || ages.from()<0 || ages.to()>120 || ages.from()>ages.to()) throw new IllegalArgumentException("Use ordered age ranges from 0 to 120");
                if(c.sourceFare()==null || c.sourceFare()==SourceFare.GROUP)
                    throw new IllegalArgumentException("Choose an individual source fare; age boundaries are validated against catalog rules");
                if((c.category()==TicketCategory.CHILD || c.category()==TicketCategory.INFANT) && c.sourceFare()!=SourceFare.CHILD_BY_AGE || c.category()==TicketCategory.ADULT && c.sourceFare()!=SourceFare.ADULT)
                    throw new IllegalArgumentException("Adult and child categories must use their matching source fare");
            }
            if((individual.participantsPerBooking().maximum()!=null && minima>individual.participantsPerBooking().maximum()) || maxima<individual.participantsPerBooking().minimum()) throw new IllegalArgumentException("Category quantities cannot satisfy the participant limits");
            for(int i=0;i<individual.categories().size();i++) for(int j=i+1;j<individual.categories().size();j++) {
                var a=individual.categories().get(i).ages();var z=individual.categories().get(j).ages();
                if(a.from()<=z.to() && z.from()<=a.to()) throw new IllegalArgumentException("Category age ranges must not overlap");
            }
        } else if(p instanceof TicketingPolicy.Group group) {
            range(group.participantsPerGroup(),1);range(group.groupsPerBooking(),1);
            if(group.participantsPerGroup().minimum()!=1 || group.participantsPerGroup().maximum()==null)
                throw new IllegalArgumentException("GYG group tickets require minimum 1 and a finite maximum group size");
            if(group.groupsPerBooking().minimum()!=1 || !Integer.valueOf(1).equals(group.groupsPerBooking().maximum())) throw new IllegalArgumentException("One group ticket per booking is supported");
            categories.add(TicketCategory.GROUP);
        }
        if(pricing instanceof RetailPricingPolicy.Managed managed && !categories.equals(managed.prices().stream().map(x->x.category()).collect(java.util.stream.Collectors.toSet())))
            throw new IllegalArgumentException("Ticket categories must match the saved managed selling-price categories");
    }
    public static void terms(ChannelBookingTerms terms) {
        if(terms==null || (terms.cancellationPolicyReference()!=null && terms.cancellationPolicyReference().length()>200)
            || (terms.cancellationTerms()!=null && terms.cancellationTerms().length()>10000))
            throw new IllegalArgumentException("Optional internal cancellation notes must not exceed 200 characters for the reference and 10000 for the text");
    }
}
