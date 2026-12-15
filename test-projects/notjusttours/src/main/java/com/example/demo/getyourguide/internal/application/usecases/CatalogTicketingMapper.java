package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.QuantityRange;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Translates channel-neutral catalog facts into a reviewable GYG mapping, without inventing age boundaries. */
public final class CatalogTicketingMapper {
    private CatalogTicketingMapper() {}
    public record Band(TicketCategory category, AgeRange ages, SourceFare sourceFare,
                       int excursionPercentage, Integer transferPercentage) {}
    public record Proposal(String mode, QuantityRange participants, List<Band> bands,
                           String fingerprint, String issue) {}

    public static Proposal derive(Source source, boolean pickup) {
        String fingerprint=fingerprint(source.toString()+":"+pickup);
        if(source.childPolicies()==null || source.minimumParticipants()==null)
            return new Proposal(source.groupCosting()?"GROUP":"INDIVIDUAL",null,List.of(),fingerprint,
                "Catalog ticket rules are unavailable. Refresh after the catalog source is available.");
        int minimumAge=source.minimumAge()==null?0:source.minimumAge();
        var participants=new QuantityRange(source.minimumParticipants(),source.maximumParticipants());
        if(minimumAge<0 || minimumAge>120 || participants.minimum()<1
            || participants.maximum()!=null && participants.maximum()<participants.minimum())
            return new Proposal(source.groupCosting()?"GROUP":"INDIVIDUAL",participants,List.of(),fingerprint,"Catalog age or participant limits cannot be mapped. Review them in the catalog.");
        // Group prices cover all participants; child discounts are not applied by catalog group costing.
        if(source.groupCosting()) return new Proposal("GROUP",participants,List.of(),fingerprint,"Configure a private package first. Catalog private cost brackets are not automatically fixed GYG group prices.");
        int maxChildAge=source.childPolicies().stream().flatMap(p->p.bands().stream()).mapToInt(ChildBand::ageTo).max().orElse(-1);
        if(maxChildAge>=120) return new Proposal("INDIVIDUAL",participants,List.of(),fingerprint,"Catalog child ages exceed the supported mapping range. Review the catalog policy.");
        List<Band> bands=new ArrayList<>();
        if(source.childrenAllowed()) {
            for(int age=minimumAge;age<=maxChildAge;age++) {
                int excursion=percentage(source,age,"EXCURSION");
                Integer transfer=pickup?percentage(source,age,"TRANSFER"):null;
                if(!bands.isEmpty()) {
                    var previous=bands.getLast();
                    if(previous.excursionPercentage()==excursion && Objects.equals(previous.transferPercentage(),transfer)) {
                        bands.set(bands.size()-1,new Band(null,new AgeRange(previous.ages().from(),age),SourceFare.CHILD_BY_AGE,excursion,transfer));
                        continue;
                    }
                }
                bands.add(new Band(null,new AgeRange(age,age),SourceFare.CHILD_BY_AGE,excursion,transfer));
            }
        }
        if(bands.size()==1) {var c=bands.getFirst();bands.set(0,new Band(TicketCategory.CHILD,c.ages(),c.sourceFare(),c.excursionPercentage(),c.transferPercentage()));}
        int adultFrom=source.childrenAllowed()?Math.max(minimumAge,maxChildAge+1):minimumAge;
        bands.add(new Band(TicketCategory.ADULT,new AgeRange(adultFrom,120),SourceFare.ADULT,100,pickup?100:null));
        String issue=bands.size()>4?"The catalog has more child price bands than the supported Infant, Child and Youth mapping. Review the channel pricing design before saving.":null;
        return new Proposal("INDIVIDUAL",participants,List.copyOf(bands),fingerprint,issue);
    }

    private static int percentage(Source source,int age,String role) {
        return source.childPolicies().stream().filter(p->p.usage().equals(role)||p.usage().equals("BOTH"))
            .flatMap(p->p.bands().stream()).filter(b->age>=b.ageFrom() && age<=b.ageTo())
            .mapToInt(ChildBand::percentage).findFirst().orElse(100);
    }

    public static void validate(Source source,boolean pickup,TicketingPolicy policy,String expectedFingerprint) {
        var proposal=derive(source,pickup);
        if(policy.fromCatalog()) {
            if(proposal.issue()!=null) throw new IllegalArgumentException(proposal.issue());
            if(!Objects.equals(expectedFingerprint,proposal.fingerprint()))
                throw new IllegalArgumentException("Catalog rules changed. Close and reopen ticket categories before saving.");
        } else if(source.childPolicies()==null || source.minimumParticipants()==null) return; // Legacy adapter compatibility.
        if(proposal.issue()!=null) throw new IllegalArgumentException(proposal.issue());
        boolean group=policy instanceof TicketingPolicy.Group;
        if(group!=source.groupCosting()) throw new IllegalArgumentException("Ticket unit must follow catalog individual or group costing");
        var quantity=group?((TicketingPolicy.Group)policy).participantsPerGroup():((TicketingPolicy.Individual)policy).participantsPerBooking();
        if(quantity.minimum()<proposal.participants().minimum() || proposal.participants().maximum()!=null
            && (quantity.maximum()==null || quantity.maximum()>proposal.participants().maximum()))
            throw new IllegalArgumentException("Participant limits must respect the catalog excursion");
        // A channel may sell a smaller party than the source allows, while keeping its admission minimum and age bands.
        if(policy.fromCatalog() && quantity.minimum()!=proposal.participants().minimum())
            throw new IllegalArgumentException("Use the minimum participants supplied by catalog");
        if(group)return;
        var categories=((TicketingPolicy.Individual)policy).categories();
        if(policy.fromCatalog() && categories.size()!=proposal.bands().size()) throw new IllegalArgumentException("Map every catalog age band once");
        for(var c:categories) {
            var matched=proposal.bands().stream().filter(b->c.ages().from()>=b.ages().from() && c.ages().to()<=b.ages().to() && c.sourceFare()==b.sourceFare()).findFirst()
                .orElseThrow(()->new IllegalArgumentException("Category ages must follow one catalog cost band; different child costs cannot share one category"));
            if(policy.fromCatalog()) {
                if(!matched.ages().equals(c.ages()) || !c.ticketsPerBooking().equals(new QuantityRange(0,quantity.maximum())))
                    throw new IllegalArgumentException("Use the age and quantity limits supplied by catalog");
                if(matched.sourceFare()==SourceFare.CHILD_BY_AGE && !Set.of(TicketCategory.INFANT,TicketCategory.CHILD,TicketCategory.YOUTH).contains(c.category())
                    || matched.sourceFare()==SourceFare.ADULT && c.category()!=TicketCategory.ADULT)
                    throw new IllegalArgumentException("Map child bands to Infant, Child or Youth and the standard fare to Adult");
            }
        }
    }
    private static String fingerprint(String value) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException e) {throw new IllegalStateException(e);}
    }
}
