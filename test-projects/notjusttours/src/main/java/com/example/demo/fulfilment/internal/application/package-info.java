/**
 * The use cases: one class per thing a person or another module can cause to happen to a fulfilment. Each opens the
 * transaction, loads the aggregate, calls the one domain method that expresses the change, and saves — the decision
 * itself belongs to the aggregate, not here.
 *
 * <p>This is also where inbound event listeners live — {@code listener/OrderPaidListener} on
 * {@code cart.OrderEvent.Paid} is the mint: a paid order becomes bookings/trips/rides here. (The old
 * {@code booking} module whose double-listening this javadoc once warned about is gone; the gate went with it.)
 */
package com.example.demo.fulfilment.internal.application;
