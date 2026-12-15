package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.cart.web.views.CartView;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.cart.internal.external.GeographyGateway;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the storefront {@link CartView} from a stored {@link Cart}, enriching each excursion item with its live
 * catalog card and doing double duty as a freshness / security gate. For every excursion item it asks the catalog for
 * the excursion's <strong>live</strong> card ({@link CatalogGateway#liveCard}): an item whose excursion is no longer
 * live (unpublished / removed) has no card and is <strong>omitted</strong> from the map, so {@link CartView#of} drops
 * it from the response.
 *
 * <p>City / country <em>names</em> are hydrated here from the card's {@code cityId} via {@link GeographyGateway#city}
 * — keeping the module boundary clean: catalog owns the excursion→city link, geography owns the name. An unresolved
 * city leaves the names {@code null}; the item is still shown. All cross-module reads go through the {@code external}
 * gateways.
 */
@Component
public class CartViewAssembler {

    private final CatalogGateway catalog;
    private final GeographyGateway geography;
    private final CurrencyGateway currency;

    CartViewAssembler(CatalogGateway catalog, GeographyGateway geography, CurrencyGateway currency) {
        this.catalog = catalog;
        this.geography = geography;
        this.currency = currency;
    }

    /** The cart as a view in {@code displayCurrency}, with non-live items dropped and live ones enriched. */
    public CartView assemble(Cart cart, Currency displayCurrency) {
        return CartView.of(cart, displayCurrency, currency, liveCards(cart));
    }

    /**
     * The RECEIPT variant (W11): the same enrichment, but a line whose excursion is no longer live is kept
     * and rendered from its frozen fallback instead of dropped. For orders past checkout — a purchase is a
     * fact, and the live-card gate is a shopping rule, not a fact-eraser.
     */
    public CartView assembleReceipt(Cart cart, Currency displayCurrency) {
        return CartView.ofReceipt(cart, displayCurrency, currency, liveCards(cart));
    }

    /** Best-effort live cards for every excursion item — absence means "no longer live", never an error. */
    private Map<UUID, CartView.ExcursionCardData> liveCards(Cart cart) {
        Map<UUID, CartView.ExcursionCardData> cards = new HashMap<>();
        cart.items().stream()
                .filter(ExcursionCartItem.class::isInstance)
                .map(ExcursionCartItem.class::cast)
                .forEach(item -> catalog.liveCard(item.getExcursion().excursionId())
                        .ifPresent(card -> cards.put(item.id(), toCardData(card))));
        return cards;
    }

    private CartView.ExcursionCardData toCardData(CatalogGateway.CardInfo card) {
        Optional<GeographyGateway.CityInfo> city =
                card.cityId() == null ? Optional.empty() : geography.city(card.cityId());
        Translated<String> cityName = city.map(GeographyGateway.CityInfo::name).orElse(null);
        Translated<String> countryName = city.map(GeographyGateway.CityInfo::countryName).orElse(null);
        return new CartView.ExcursionCardData(
                card.title(), card.type(), card.coverImageId(), cityName, countryName,
                card.meetingPointDescription(), card.meetingPointAddress());
    }
}
