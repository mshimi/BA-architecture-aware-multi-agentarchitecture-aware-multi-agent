package com.example.demo.getyourguide.internal.domain.product;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.money.*;
import java.math.*;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GygConfigurationPricingTest {
    Money money(String v) { return new Money(new BigDecimal(v),Currency.EUR); }
    FromSource policy(String profit) { return new FromSource(Currency.EUR,new BigDecimal(profit),RoundingMode.CEILING,AdjustmentMethod.PROFIT_AFTER_COMMISSION); }
    @Test void recoversCommissionAndAddsProfitAfterTheDeduction() {
        assertThat(policy("0").applyTo(money("100"),new BigDecimal("20"))).isEqualTo(money("125"));
        assertThat(policy("20").applyTo(money("100"),new BigDecimal("20"))).isEqualTo(money("150"));
        assertThat(policy("20").applyTo(money("100"),new BigDecimal("25"))).isEqualTo(money("160"));
        assertThat(policy("0").applyTo(money("0"),BigDecimal.ZERO)).isEqualTo(money("0"));
    }
    @Test void roundsUpWithoutLosingAFractionOfACent() {
        var p=policy("0").applyTo(money("0.01"),new BigDecimal("33.3333"));
        assertThat(p).isEqualTo(money("0.02"));
        assertThat(p.amount().multiply(new BigDecimal("0.666667"))).isGreaterThanOrEqualTo(new BigDecimal("0.01"));
        assertThatThrownBy(()->new FromSource(Currency.EUR,BigDecimal.ZERO,RoundingMode.DOWN,AdjustmentMethod.PROFIT_AFTER_COMMISSION)
            .applyTo(money("100"),BigDecimal.TEN)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void missingConfigurationAndLegacyLossMakingPricesAreRejected() {
        assertThatThrownBy(()->policy("0").applyTo(money("100"))).hasMessageContaining("configuration");
        assertThatThrownBy(()->policy("0").applyTo(money("100"),null)).hasMessageContaining("Commission");
        var legacy=new FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.HALF_UP,AdjustmentMethod.ADD_MARKUP);
        assertThatThrownBy(()->legacy.applyTo(money("100"),new BigDecimal("20"))).hasMessageContaining("does not cover");
    }
    @Test void configurationRejectsInvalidRatesAndLeadTimes() {
        for(String rate:new String[]{"-1","100","101","0.00001"})
            assertThatThrownBy(()->config(rate,24)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->config("20",-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->config("20",8761)).isInstanceOf(IllegalArgumentException.class);
        assertThat(config("0",0).minimumLeadHours()).isZero();
    }
    @Test void leadTimeUsesDepartureInstantAndClosesExactlyAtTheDeadline() {
        var departure=OffsetDateTime.parse("2026-10-25T08:00:00+02:00");
        var c=config("20",24);var deadline=Instant.parse("2026-10-24T06:00:00Z");
        assertThat(c.bookingDeadline(departure)).isEqualTo(deadline);
        assertThat(c.acceptsNewBooking(departure,deadline.minusNanos(1))).isTrue();
        assertThat(c.acceptsNewBooking(departure,deadline)).isFalse();
        assertThat(config("20",0).acceptsNewBooking(departure,departure.toInstant())).isFalse();
    }
    GygConfiguration config(String rate,int hours) { return new GygConfiguration(ChannelEnvironment.SANDBOX,0,new BigDecimal(rate),hours,UUID.randomUUID(),Instant.EPOCH); }
}
