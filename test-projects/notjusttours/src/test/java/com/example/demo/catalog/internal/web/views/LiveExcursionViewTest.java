package com.example.demo.catalog.internal.web.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Verifies {@link LiveExcursionView} serializes the excursion flat (via {@code @JsonUnwrapped}) plus a live block. */
class LiveExcursionViewTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void serializesTheExcursionFieldsFlatAlongsideTheLiveBlock() {
        ExcursionView excursion = ExcursionView.builder()
                .id(UUID.randomUUID())
                .slug("desert-safari")
                .type(ExcursionType.SHARED)
                .status(ExcursionStatus.PUBLISHED)
                .build();
        LiveExcursionView.Live live = LiveExcursionView.Live.builder()
                .state(State.LIVE)
                .currency(Currency.EUR)
                .fromPrice(new BigDecimal("100.00"))
                .fromPriceAfterOffer(new BigDecimal("80.00"))
                .offerKind(OfferKind.PERCENTAGE_DISCOUNT)
                .bookingCount(50)
                .reviewCount(10)
                .averageRating(new BigDecimal("4.50"))
                .build();

        String json = JSON.writeValueAsString(LiveExcursionView.builder().excursion(excursion).live(live).build());

        // The excursion fields are FLAT (unwrapped), not nested under an "excursion" key.
        assertThat(json).contains("\"slug\":\"desert-safari\"");
        assertThat(json).contains("\"type\":\"SHARED\"");
        assertThat(json).doesNotContain("\"excursion\":");
        // The live projection is nested under "live".
        assertThat(json).contains("\"live\":{");
        assertThat(json).contains("\"state\":\"LIVE\"");
        assertThat(json).contains("\"fromPrice\":100.00");
        assertThat(json).contains("\"fromPriceAfterOffer\":80.00");
        assertThat(json).contains("\"bookingCount\":50");
    }
}
