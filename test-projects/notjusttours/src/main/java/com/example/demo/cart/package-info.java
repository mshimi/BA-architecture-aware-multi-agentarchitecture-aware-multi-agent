/**
 * The commercial-transaction module: the shopping {@code Cart} (guest + customer, hold-based items) and the
 * checkout {@code Order} (promo, currency, booking fields, payment orchestration against the {@code payment}
 * module). Ends at PAID: marking the order paid raises {@link com.example.demo.cart.OrderEvent.Paid}, which the
 * {@code booking} module consumes to mint fulfilment bookings — pulling the frozen
 * {@link com.example.demo.cart.PaidOrder} snapshot back through the read-only
 * {@link com.example.demo.cart.PaidOrders} port. This module never depends on {@code booking} (no cycle).
 *
 * <p>The root package is the public API: the order events, the paid-order snapshot port + DTOs, and the frozen
 * value objects shared with fulfilment ({@code BookingFields}, {@code Party}, the {@code Breakdown} family,
 * {@code PickupSnapshot}, {@code CancellationSnapshot}, {@code TransferWay}) — booking persists these snapshots
 * on its aggregates. Guest carts merge into the customer cart on {@code security}'s {@code GuestAuthenticated}.
 *
 * <h2>Shape</h2>
 * Deliberately NOT the standard {@code internal/{application,domain,infrastructure,queries,web}} anatomy:
 * this module holds two bounded sub-contexts with different lifecycles — {@code internal/cart} (the mutable
 * basket) and {@code internal/order} (the frozen checkout) — each carrying its own layers, plus
 * {@code internal/shared} for what both own together and {@code internal/external} for the outbound
 * gateways. Splitting by sub-context first keeps a basket change from ever touching frozen order code.
 */
package com.example.demo.cart;
