package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.math.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation.*;

class PreviewPriceCalculationTest {
    Money money(String v){return new Money(new BigDecimal(v),Currency.EUR);}
    @Test void sharedRoundsEachCompleteUnitBeforeMultiplicationAndIncludesPickupOnce() {
        var policy=new RetailPricingPolicy.FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.CEILING,RetailPricingPolicy.AdjustmentMethod.COVER_COMMISSION);
        var quote=calculate(policy,List.of(new NetLine("Adult",2,money("10.01"),money("7")),new NetLine("Child age 5",1,money("5"),money("3.50"))),List.of(),3);
        assertThat(quote.lines()).extracting(l->l.unitPrice().amount()).containsExactly(new BigDecimal("21.27"),new BigDecimal("10.63"));
        assertThat(quote.total()).isEqualTo(money("53.17"));
    }
    @Test void privateGroupKeepsOneWholePartyCostIncludingTransfer() {
        var quote=calculate(new RetailPricingPolicy.FromSource(Currency.EUR,new BigDecimal("20"),RoundingMode.HALF_UP),
                List.of(new NetLine("Whole private party",1,money("100"),money("175"))),List.of(),3);
        assertThat(quote.lines()).hasSize(1);assertThat(quote.total()).isEqualTo(money("330"));
    }
    @Test void managedTotalsUseExactAuthoredAmountsIncludingFreeCategoriesWithoutAddingNet() {
        var policy=new RetailPricingPolicy.Managed(Currency.EUR,List.of(new CategoryRetailPrice(TicketCategory.ADULT,money("70"),null),new CategoryRetailPrice(TicketCategory.INFANT,money("0"),null)));
        var quote=calculate(policy,List.of(new NetLine("Adult",2,money("999"),money("999"))),List.of(new Quantity(TicketCategory.ADULT,2),new Quantity(TicketCategory.INFANT,1)),3);
        assertThat(quote.total()).isEqualTo(money("140"));
        assertThatThrownBy(()->calculate(policy,List.of(),List.of(new Quantity(TicketCategory.ADULT,1)),3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->calculate(policy,List.of(),List.of(new Quantity(TicketCategory.CHILD,3)),3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->calculate(policy,List.of(),List.of(new Quantity(TicketCategory.ADULT,2),new Quantity(TicketCategory.ADULT,1)),3)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void groupManagedPreviewsOneGroupOnlyAndSourceCannotMixManagedQuantities() {
        var policy=new RetailPricingPolicy.Managed(Currency.EUR,List.of(new CategoryRetailPrice(TicketCategory.GROUP,money("150.50"),null)));
        assertThat(calculate(policy,List.of(),List.of(new Quantity(TicketCategory.GROUP,1)),4).total()).isEqualTo(money("150.50"));
        assertThatThrownBy(()->calculate(policy,List.of(),List.of(new Quantity(TicketCategory.GROUP,2)),4)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->calculate(new RetailPricingPolicy.FromSource(Currency.EUR,BigDecimal.ZERO,RoundingMode.HALF_UP),List.of(),List.of(new Quantity(TicketCategory.ADULT,1)),1)).isInstanceOf(IllegalArgumentException.class);
    }
}
