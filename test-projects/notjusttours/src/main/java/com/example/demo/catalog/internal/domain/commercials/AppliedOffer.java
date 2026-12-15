package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * The offer resolved for a quote and how much it would save (off the customer gross price) — the best applicable
 * live offer under the config's offer strategy. Carried by {@link DeparturePricing} (as an id + saving); the
 * discount is applied by a higher layer, never subtracted from the supplier NET.
 *
 * @param offerId the winning offer's id
 * @param kind    the offer kind name (e.g. {@code PERCENTAGE_DISCOUNT})
 * @param saving  how much it lowers the gross price
 */
public record AppliedOffer(UUID offerId, String kind, Money saving) {}
