package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.cart.web.CartViewAssembler;
import com.example.demo.cart.internal.cart.web.views.CartView;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * The cart view is enriched at read time with each excursion's <em>live</em> card ({@code title} / {@code type} /
 * cover image / city + country) via {@link CartViewAssembler}, which also acts as a freshness / security gate: an item
 * whose excursion is no longer live is dropped from the response. City / country names are hydrated from geography.
 */
class CartViewEnrichmentIntegrationTest extends CartPricingFixtures {

    @Autowired
    CartViewAssembler cartViewAssembler;

    @Autowired
    GetCartUseCase getCart;

    private UUID seedBookable(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        return id;
    }

    @Test
    @Transactional
    void aLiveExcursionItemIsEnrichedWithItsCardFields() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Hurghada")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));

        UUID id = seedBookable("Card Enrich");
        setCity(id, cityId);
        makeLive(id);

        UUID user = UUID.randomUUID();
        addAndLoadItem(command(user, OwnerType.GUEST, slug("Card Enrich"), DEPARTURE, SLOT, null, 1, List.of()));

        CartView view = cartViewAssembler.assemble(getCart.execute(user, OwnerType.GUEST), Currency.EUR);

        assertThat(view.items()).hasSize(1);
        CartView.ExcursionItemView item = (CartView.ExcursionItemView) view.items().get(0);
        assertThat(item.title().get(Language.ENGLISH)).isEqualTo("Card Enrich");
        assertThat(item.type()).isEqualTo(CatalogGateway.ExcursionKind.SHARED);
        assertThat(item.city().get(Language.ENGLISH)).isEqualTo("Hurghada");
        assertThat(item.country().get(Language.ENGLISH)).isEqualTo("Egypt");
        // The fixture policy (48hâ†’100%, 24hâ†’50%, else 0%) reduced to its refunding tiers, most-hours-first;
        // the zero-refund tier is dropped, and no policy id / name crosses to the storefront.
        assertThat(item.cancellation().tiers()).containsExactly(
                new CartView.CancellationView.TierView(48, 100),
                new CartView.CancellationView.TierView(24, 50));
    }

    @Test
    @Transactional
    void aNonLiveExcursionItemIsDroppedFromTheView() {
        UUID id = seedBookable("Card Drop");
        // deliberately NOT made live â€” the excursion is bookable (so it can be added) but has no live card.

        UUID user = UUID.randomUUID();
        addAndLoadItem(command(user, OwnerType.GUEST, slug("Card Drop"), DEPARTURE, SLOT, null, 1, List.of()));

        CartView view = cartViewAssembler.assemble(getCart.execute(user, OwnerType.GUEST), Currency.EUR);

        assertThat(view.items()).isEmpty();
    }

    @Test
    @Transactional
    void onlyTheLiveItemSurvivesWhenACartMixesLiveAndNonLive() {
        UUID live = seedBookable("Card Mixed Live");
        makeLive(live);
        UUID stale = seedBookable("Card Mixed Stale"); // bookable but never made live

        UUID user = UUID.randomUUID();
        addAndLoadItem(command(user, OwnerType.GUEST, slug("Card Mixed Live"), DEPARTURE, SLOT, null, 1, List.of()));
        addAndLoadItem(command(user, OwnerType.GUEST, slug("Card Mixed Stale"), DEPARTURE, SLOT, null, 1, List.of()));

        CartView view = cartViewAssembler.assemble(getCart.execute(user, OwnerType.GUEST), Currency.EUR);

        assertThat(view.items()).hasSize(1);
        assertThat(((CartView.ExcursionItemView) view.items().get(0)).title().get(Language.ENGLISH))
                .isEqualTo("Card Mixed Live");
    }
}
