package com.example.demo.getyourguide.internal.domain.product;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class OptionRulesTest {
    final UUID actor=UUID.randomUUID();final Instant now=Instant.EPOCH;
    CategoryDefinition category(TicketCategory c,int from,int to,SourceFare fare) { return new CategoryDefinition(c,new AgeRange(from,to),new QuantityRange(0,20),fare); }
    TicketingPolicy.Individual individual(CategoryDefinition... c) {return new TicketingPolicy.Individual(List.of(c),new QuantityRange(1,20));}
    @Test void ticketAgesQuantitiesAndPricingCannotContradictEachOther() {
        var adult=category(TicketCategory.ADULT,18,120,SourceFare.ADULT);var child=category(TicketCategory.CHILD,8,17,SourceFare.CHILD_BY_AGE);
        OptionRulesValidation.ticketing(individual(adult,child),null);
        for(var bad:List.of(individual(adult,adult),individual(adult,category(TicketCategory.YOUTH,18,25,SourceFare.ADULT)),
            individual(category(TicketCategory.CHILD,8,18,SourceFare.ADULT)),individual(category(TicketCategory.GROUP,18,120,SourceFare.ADULT))))
            assertThatThrownBy(()->OptionRulesValidation.ticketing(bad,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->OptionRulesValidation.ticketing(new TicketingPolicy.Group(new QuantityRange(4,2),new QuantityRange(1,1)),null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->OptionRulesValidation.ticketing(new TicketingPolicy.Group(new QuantityRange(1,10),new QuantityRange(1,2)),null)).isInstanceOf(IllegalArgumentException.class);
        var price=new RetailPricingPolicy.Managed(Currency.USD,List.of(new CategoryRetailPrice(TicketCategory.ADULT,new Money(BigDecimal.TEN,Currency.USD),null)));
        assertThatThrownBy(()->OptionRulesValidation.ticketing(individual(adult,child),price)).hasMessageContaining("match");
    }
    @Test void sectionChangesPreserveOtherSectionsAndDoNotIncrementOnNoop() {
        var p=GygProduct.createDraft(UUID.randomUUID(),ChannelEnvironment.SANDBOX,ProductContent.empty(),List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),actor,now);
        var id=p.snapshot().options().getFirst().id();p.configureOptionSchedule(id,new OptionSchedulePolicy.InheritSourceDepartures(),actor,now);
        var schedule=p.snapshot().options().getFirst().configuration().schedule();
        var attendance=new Attendance.MeetingPoint("Source meeting address");p.configureOptionAttendance(id,attendance,actor,now);
        var tickets=individual(category(TicketCategory.ADULT,18,120,SourceFare.ADULT));p.configureOptionTicketing(id,tickets,actor,now);
        var terms=new ChannelBookingTerms("agreed-policy","Agreed terms",true);p.configureOptionBookingTerms(id,terms,actor,now);
        var before=p.snapshot();assertThat(p.configureOptionBookingTerms(id,terms,actor,now.plusSeconds(1))).isFalse();
        assertThat(p.snapshot()).isEqualTo(before);assertThat(before.options().getFirst().configuration().schedule()).isEqualTo(schedule);
        assertThat(before.options().getFirst().configurationRevision()).isEqualTo(4);
        assertThatThrownBy(()->p.configureOptionAttendance(id,new Attendance.PickupZoneGroup("Wrong",List.of(new Attendance.PickupArea(UUID.randomUUID(),UUID.randomUUID()))),actor,now)).hasMessageContaining("mapped");
    }
    @Test void cancellationNotesAreOptionalButLengthLimited() {
        OptionRulesValidation.terms(new ChannelBookingTerms(null,null,false));
        OptionRulesValidation.terms(new ChannelBookingTerms(""," ",false));
        assertThatThrownBy(()->OptionRulesValidation.terms(new ChannelBookingTerms("ref","a".repeat(10001),false))).isInstanceOf(IllegalArgumentException.class);
    }
}
