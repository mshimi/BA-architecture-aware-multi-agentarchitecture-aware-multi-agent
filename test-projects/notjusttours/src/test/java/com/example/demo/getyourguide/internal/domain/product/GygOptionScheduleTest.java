package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.getyourguide.internal.domain.product.connection.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GygOptionScheduleTest {
    final UUID actor = UUID.randomUUID();
    final Instant now = Instant.parse("2026-09-09T00:00:00Z");
    GygProduct product() { return GygProduct.createDraft(UUID.randomUUID(),ChannelEnvironment.SANDBOX,ProductContent.empty(),
            List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),actor,now); }
    @Test void scheduleOnlyPreservesOtherSectionsAndNoopKeepsRevisionAndAudit() {
        var s=product().snapshot(); var child=s.options().getFirst();
        var terms=new ChannelBookingTerms("standard","Keep terms",true);
        var config=new OptionConfiguration(null,new LanguageSelection("de"),new InheritSourceDepartures(),null,null,null,null,terms);
        var restored=new GygOption.State(child.id(),child.supplierProductId(),child.title(),child.description(),OptionState.DRAFT,3,child.mapping(),config,null,RemoteConnectionState.UNLINKED);
        var product=GygProduct.restore(new GygProduct.State(s.id(),s.environment(),s.content(),s.state(),null,List.of(restored),s.audit(),List.of()),4);
        var restricted=new RestrictSourceDepartures(Set.of(LocalTime.of(8,0),LocalTime.of(14,0)),List.of());
        assertThat(product.configureOptionSchedule(child.id(),restricted,actor,now.plusSeconds(1))).isTrue();
        var saved=product.snapshot(); var option=saved.options().getFirst();
        assertThat(option.configurationRevision()).isEqualTo(4);
        assertThat(option.configuration().bookingTerms()).isEqualTo(terms);
        assertThat(option.configuration().language()).isEqualTo(config.language());
        assertThat(option.mapping()).isEqualTo(child.mapping());
        assertThat(option.supplierProductId()).isEqualTo(child.supplierProductId());
        assertThat(product.configureOptionSchedule(child.id(),restricted,actor,now.plusSeconds(2))).isFalse();
        assertThat(product.snapshot()).isEqualTo(saved);
    }
    @Test void scheduleRejectsLinkedNonDraftChildrenAndNonDraftOwners() {
        var s=product().snapshot();var c=s.options().getFirst();
        for(var linked:List.of(true,false)) {
            var child=new GygOption.State(c.id(),c.supplierProductId(),c.title(),c.description(),linked?OptionState.DRAFT:OptionState.ENABLED,0,c.mapping(),null,
                    linked?new RemoteOptionLink(123,now,actor):null,linked?RemoteConnectionState.LINKED:RemoteConnectionState.UNLINKED);
            var p=GygProduct.restore(new GygProduct.State(s.id(),s.environment(),s.content(),s.state(),null,List.of(child),s.audit(),List.of()),0);
            assertThatThrownBy(()->p.configureOptionSchedule(c.id(),new InheritSourceDepartures(),actor,now)).isInstanceOf(IllegalStateException.class);
            assertThat(p.snapshot().options()).containsExactly(child);
        }
        var p=GygProduct.restore(new GygProduct.State(s.id(),s.environment(),s.content(),ProductState.ARCHIVED,null,s.options(),s.audit(),List.of()),0);
        assertThatThrownBy(()->p.configureOptionSchedule(c.id(),new InheritSourceDepartures(),actor,now)).isInstanceOf(IllegalStateException.class);
    }
    @Test void dateFiltersValidateAndNormalizeWithoutInventingTimes() {
        assertThatThrownBy(()->new RestrictSourceDepartures(Set.of(),List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new RestrictSourceDepartures(Set.of(LocalTime.NOON),List.of(new DateRange(null,null)))).isInstanceOf(IllegalArgumentException.class);
        var early=new DateRange(null,LocalDate.of(2026,10,1)); var late=new DateRange(LocalDate.of(2026,11,1),null);
        assertThat(new RestrictSourceDepartures(Set.of(LocalTime.NOON),List.of(late,early,late)).dateRanges()).containsExactly(early,late);
    }
}
