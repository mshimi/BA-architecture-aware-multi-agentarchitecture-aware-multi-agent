package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.getyourguide.internal.domain.product.connection.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GygOptionPricingTest {
    Money money(String value) { return new Money(new BigDecimal(value),Currency.EUR); }
    CategoryRetailPrice price(TicketCategory category,String value) { return new CategoryRetailPrice(category,money(value),null); }
    @Test void markupAndCommissionHaveDifferentExplicitArithmeticAndOneRounding() {
        assertThat(new FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.HALF_UP,AdjustmentMethod.ADD_MARKUP).applyTo(money("100"))).isEqualTo(money("120"));
        assertThat(new FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.HALF_UP,AdjustmentMethod.COVER_COMMISSION).applyTo(money("100"))).isEqualTo(money("125"));
        assertThat(new FromSource(Currency.EUR,new BigDecimal("10"),RoundingMode.HALF_UP).applyTo(money("10.01"))).isEqualTo(money("11.01"));
        assertThat(new FromSource(Currency.EUR,new BigDecimal("10"),RoundingMode.CEILING).applyTo(money("10.01"))).isEqualTo(money("11.02"));
        assertThat(new FromSource(Currency.EUR,new BigDecimal("10"),RoundingMode.DOWN).applyTo(money("10.01"))).isEqualTo(money("11.01"));
        assertThat(new FromSource(Currency.EUR,BigDecimal.ZERO,RoundingMode.HALF_UP).applyTo(money("0"))).isEqualTo(money("0"));
        assertThat(new FromSource(Currency.EUR,new BigDecimal("20.0000"),RoundingMode.HALF_UP))
                .isEqualTo(new FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.HALF_UP));
    }
    @Test void sourceCalculationRejectsInvalidPercentCurrencyAndRounding() {
        for(var percentage:List.of("-1","100","101")) assertThatThrownBy(()->new FromSource(Currency.EUR,new BigDecimal(percentage),RoundingMode.HALF_UP,AdjustmentMethod.COVER_COMMISSION).applyTo(money("100"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new FromSource(Currency.EUR,new BigDecimal("1.12345"),RoundingMode.HALF_UP).applyTo(money("10"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new FromSource(Currency.EUR,BigDecimal.TEN,RoundingMode.UNNECESSARY).applyTo(money("10"))).isInstanceOf(IllegalArgumentException.class);
        var policy=new FromSource(Currency.EUR,BigDecimal.TEN,RoundingMode.HALF_UP);
        assertThatThrownBy(()->policy.applyTo(new Money(BigDecimal.TEN,Currency.USD))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->policy.applyTo(money("-10"))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void managedValidationRejectsDuplicateMixedCollectiveAndWrongCurrencyButAllowsFreeCategories() {
        PricingValidation.validate(new Managed(Currency.EUR,List.of(price(TicketCategory.ADULT,"100"),price(TicketCategory.INFANT,"0"))));
        for(var prices:List.of(List.of(price(TicketCategory.ADULT,"100"),price(TicketCategory.ADULT,"20")),
                List.of(price(TicketCategory.ADULT,"100"),price(TicketCategory.GROUP,"100")),List.of(price(TicketCategory.COLLECTIVE,"100")),
                List.of(price(TicketCategory.ADULT,"-1")),List.of(new CategoryRetailPrice(TicketCategory.ADULT,new Money(BigDecimal.TEN,Currency.USD),null))))
            assertThatThrownBy(()->PricingValidation.validate(new Managed(Currency.EUR,prices))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void pricesPreserveScheduleIdentityOtherSectionsAndNoopRevision() {
        var actor=UUID.randomUUID();var now=Instant.parse("2026-09-09T12:00:00Z");
        var p=GygProduct.createDraft(UUID.randomUUID(),ChannelEnvironment.SANDBOX,ProductContent.empty(),List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),actor,now);
        var id=p.snapshot().options().getFirst().id();
        p.configureOptionSchedule(id,new RestrictSourceDepartures(Set.of(LocalTime.of(8,0),LocalTime.of(14,0)),List.of()),actor,now);
        var before=p.snapshot();var prices=new Managed(Currency.EUR,List.of(price(TicketCategory.ADULT,"100")));
        assertThat(p.configureOptionPricing(id,prices,actor,now.plusSeconds(1))).isTrue();
        var saved=p.snapshot();var option=saved.options().getFirst();
        assertThat(option.configurationRevision()).isEqualTo(2);assertThat(option.configuration().schedule()).isEqualTo(before.options().getFirst().configuration().schedule());
        assertThat(option.mapping()).isEqualTo(before.options().getFirst().mapping());assertThat(option.supplierProductId()).isEqualTo(before.options().getFirst().supplierProductId());
        assertThat(p.configureOptionPricing(id,prices,actor,now.plusSeconds(2))).isFalse();assertThat(p.snapshot()).isEqualTo(saved);
        var linked=new GygOption.State(option.id(),option.supplierProductId(),option.title(),option.description(),OptionState.DRAFT,2,option.mapping(),option.configuration(),new RemoteOptionLink(1,now,actor),RemoteConnectionState.LINKED);
        var frozen=GygProduct.restore(new GygProduct.State(saved.id(),saved.environment(),saved.content(),saved.state(),null,List.of(linked),saved.audit(),List.of()),1);
        assertThatThrownBy(()->frozen.configureOptionPricing(id,prices,actor,now)).isInstanceOf(IllegalStateException.class);
    }
}
