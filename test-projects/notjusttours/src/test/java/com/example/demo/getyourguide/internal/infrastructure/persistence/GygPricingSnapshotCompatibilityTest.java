package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class GygPricingSnapshotCompatibilityTest {
    @Test void legacySourceSnapshotRetainsMarkupMeaningAndNewCommissionRoundTrips() {
        var codec = new GygSnapshotCodec();
        var json = """
                {"kind":"from-source","currency":"EUR","markupPercentage":20,"roundingMode":"HALF_UP"}
                """;
        var legacy = (RetailPricingPolicy.FromSource) codec.read(json, RetailPricingPolicy.class);
        assertThat(legacy.adjustmentMethod()).isEqualTo(RetailPricingPolicy.AdjustmentMethod.ADD_MARKUP);
        assertThat(legacy.applyTo(new Money(new BigDecimal("100"),Currency.EUR)).amount()).isEqualByComparingTo("120");
        var commission = codec.read(json.replace("20,", "20,\"adjustmentMethod\":\"COVER_COMMISSION\","),RetailPricingPolicy.class);
        assertThat(codec.read(codec.write(commission),RetailPricingPolicy.class)).isEqualTo(commission);
        assertThat(((RetailPricingPolicy.FromSource)commission).applyTo(new Money(new BigDecimal("100"),Currency.EUR)).amount()).isEqualByComparingTo("125");
    }
}
