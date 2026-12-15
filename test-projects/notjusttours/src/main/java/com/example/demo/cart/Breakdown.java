package com.example.demo.cart;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * The priced breakdown of a single {@link CartItem}. Sealed with a concrete shape per service kind:
 * {@link ExcursionBreakdown} (per-pax excursion lines + offer + transfer) and {@link TransferBreakdown} (per-way
 * lines). Every line is marked up from a supplier NET {@code cost} to a {@code sales} price; the {@link #grandTotal()}
 * is the amount the customer pays for the item. Persisted on the item as a polymorphic JSON document — the
 * {@code "type"} discriminator names the concrete kind on read.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ExcursionBreakdown.class, name = "EXCURSION"),
    @JsonSubTypes.Type(value = TransferBreakdown.class, name = "TRANSFER")
})
public sealed interface Breakdown permits ExcursionBreakdown, TransferBreakdown {

    /** What the customer pays for this item — marked up, offer applied, transfer included. */
    Money grandTotal();

    /** The currency every {@link Money} in the breakdown is expressed in. */
    Currency currency();
}
