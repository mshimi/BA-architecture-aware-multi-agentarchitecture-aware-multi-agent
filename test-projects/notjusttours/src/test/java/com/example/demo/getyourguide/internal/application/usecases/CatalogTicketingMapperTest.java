package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.*;
import com.example.demo.getyourguide.internal.domain.product.OptionRulesValidation;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.QuantityRange;
import com.example.demo.shared.domain.money.Currency;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class CatalogTicketingMapperTest {
    Source source(ChildPolicy... policies) {return new Source(Currency.USD,false,8,true,1,20,List.of(policies));}
    ChildPolicy policy(String role,ChildBand... bands) {return new ChildPolicy(role,List.of(bands));}
    TicketingPolicy.Individual tickets(CatalogTicketingMapper.Proposal p) {
        return new TicketingPolicy.Individual(p.bands().stream().map(b->new CategoryDefinition(b.category(),b.ages(),new QuantityRange(0,p.participants().maximum()),b.sourceFare())).toList(),p.participants(),true);
    }
    @Test void usesCatalogAdultBoundaryAndParticipantLimits() {
        var s=source(policy("BOTH",new ChildBand(0,11,70)));
        var p=CatalogTicketingMapper.derive(s,true);var t=tickets(p);
        assertThat(p.bands().getFirst().ages()).isEqualTo(new AgeRange(8,11));
        assertThat(p.bands().getLast().ages().from()).isEqualTo(12);
        assertThat(p.participants()).isEqualTo(new QuantityRange(1,20));
        OptionRulesValidation.ticketing(t,null);CatalogTicketingMapper.validate(s,true,t,p.fingerprint());
    }
    @Test void combinesOnlyAdjacentBandsWithMatchingExcursionAndTransferCosts() {
        var s=source(policy("EXCURSION",new ChildBand(0,9,70),new ChildBand(10,11,70)),policy("TRANSFER",new ChildBand(0,8,0),new ChildBand(9,11,100)));
        var pickup=CatalogTicketingMapper.derive(s,true);
        assertThat(pickup.bands()).hasSize(3);
        assertThat(pickup.bands().getFirst().category()).isNull();
        assertThat(pickup.bands().getFirst().ages()).isEqualTo(new AgeRange(8,8));
        assertThat(pickup.bands().get(1).ages()).isEqualTo(new AgeRange(9,11));
        var meeting=CatalogTicketingMapper.derive(s,false);
        assertThat(meeting.bands()).hasSize(2);
        assertThat(meeting.bands().getFirst().category()).isEqualTo(TicketCategory.CHILD);
        assertThat(meeting.bands().getFirst().transferPercentage()).isNull();
    }
    @Test void uncoveredAgesPayFullCostAndAreNotSilentlyDiscounted() {
        var p=CatalogTicketingMapper.derive(source(policy("EXCURSION",new ChildBand(8,9,50),new ChildBand(11,12,70))),false);
        assertThat(p.bands()).hasSize(4);
        assertThat(p.bands().get(1).ages()).isEqualTo(new AgeRange(10,10));
        assertThat(p.bands().get(1).excursionPercentage()).isEqualTo(100);
    }
    @Test void rejectsStaleSourceAndForgedAgeOrQuantityOverrides() {
        var s=source(policy("BOTH",new ChildBand(0,11,70)));var p=CatalogTicketingMapper.derive(s,true);var t=tickets(p);
        assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,t,"old")).hasMessageContaining("changed");
        var altered=new TicketingPolicy.Individual(List.of(new CategoryDefinition(TicketCategory.CHILD,new AgeRange(8,17),new QuantityRange(0,20),SourceFare.CHILD_BY_AGE),t.categories().getLast()),p.participants(),true);
        assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,altered,p.fingerprint())).hasMessageContaining("cost band");
        var oversized=new TicketingPolicy.Individual(t.categories(),new QuantityRange(1,21),true);
        assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,oversized,p.fingerprint())).hasMessageContaining("limits");
    }
    @Test void respectsNoChildAdmissionAndNoChildDiscountsWithoutInventingAge18() {
        var p=CatalogTicketingMapper.derive(new Source(Currency.USD,false,12,false,1,null,List.of()),false);
        assertThat(p.bands()).hasSize(1);assertThat(p.bands().getFirst().ages().from()).isEqualTo(12);
        OptionRulesValidation.ticketing(tickets(p),null);
        var allAges=CatalogTicketingMapper.derive(new Source(Currency.USD,false,null,true,1,null,List.of()),false);
        assertThat(allAges.bands().getFirst().ages().from()).isZero();
    }
    @Test void catalogCategoriesAllowALowerChannelMaximumWithoutChangingAgeRules() {
        for(Integer sourceMaximum:Arrays.asList(null,20)) {
            var s=new Source(Currency.USD,false,8,true,1,sourceMaximum,List.of(policy("BOTH",new ChildBand(0,11,70))));
            var p=CatalogTicketingMapper.derive(s,true);
            var categories=tickets(p).categories().stream().map(c->new CategoryDefinition(c.category(),c.ages(),new QuantityRange(0,10),c.sourceFare())).toList();
            var capped=new TicketingPolicy.Individual(categories,new QuantityRange(1,10),true);
            OptionRulesValidation.ticketing(capped,null);
            assertThatCode(()->CatalogTicketingMapper.validate(s,true,capped,p.fingerprint())).doesNotThrowAnyException();
            assertThatCode(()->CatalogTicketingMapper.validate(s,true,tickets(p),p.fingerprint())).doesNotThrowAnyException();
            assertThat(capped.fromCatalog()).isTrue();
            assertThat(capped.categories().getLast().ages()).isEqualTo(new AgeRange(12,120));
            assertThat(CatalogTicketingMapper.derive(s,true).participants().maximum()).isEqualTo(sourceMaximum);
            var alteredMinimum=new TicketingPolicy.Individual(categories,new QuantityRange(2,10),true);
            assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,alteredMinimum,p.fingerprint())).hasMessageContaining("minimum participants");
            var inconsistentCategory=new TicketingPolicy.Individual(tickets(p).categories(),new QuantityRange(1,10),true);
            assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,inconsistentCategory,p.fingerprint())).hasMessageContaining("quantity limits");
        }
    }
    @Test void channelMaximumCannotRemoveOrExceedTheCatalogMaximum() {
        var s=source(policy("BOTH",new ChildBand(0,11,70)));var p=CatalogTicketingMapper.derive(s,true);
        for(Integer maximum:Arrays.asList(null,21)) {
            var categories=tickets(p).categories().stream().map(c->new CategoryDefinition(c.category(),c.ages(),new QuantityRange(0,maximum),c.sourceFare())).toList();
            var widened=new TicketingPolicy.Individual(categories,new QuantityRange(1,maximum),true);
            assertThatThrownBy(()->CatalogTicketingMapper.validate(s,true,widened,p.fingerprint())).hasMessageContaining("respect the catalog");
        }
    }
    @Test void privateCostingRequiresAnExplicitPackageInsteadOfAutomaticGroupMapping() {
        var s=new Source(Currency.USD,true,8,true,2,7,List.of());var p=CatalogTicketingMapper.derive(s,true);
        assertThat(p.mode()).isEqualTo("GROUP");assertThat(p.bands()).isEmpty();
        var t=new TicketingPolicy.Group(p.participants(),new QuantityRange(1,1),true);
        assertThat(p.issue()).contains("private package");
        assertThatThrownBy(()->OptionRulesValidation.ticketing(t,null)).hasMessageContaining("minimum 1");
    }
    @Test void missingMetadataAndTooManyBandsNeedReview() {
        assertThat(CatalogTicketingMapper.derive(new Source(Currency.USD,false),false).issue()).contains("unavailable");
        var p=CatalogTicketingMapper.derive(source(policy("EXCURSION",new ChildBand(8,8,10),new ChildBand(9,9,20),new ChildBand(10,10,30),new ChildBand(11,11,40))),false);
        assertThat(p.issue()).contains("more child price bands");
    }
}
