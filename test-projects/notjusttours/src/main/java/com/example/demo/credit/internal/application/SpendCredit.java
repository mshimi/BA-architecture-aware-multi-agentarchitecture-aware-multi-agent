package com.example.demo.credit.internal.application;

import java.util.UUID;

/** Finishing what a checkout started — the hold either becomes a spend, or goes back. */
public interface SpendCredit {

    /**
     * The order was paid: the hold is final.
     *
     * <p>This is the act that splits lots. Idempotent — a redelivered {@code Paid} must not spend twice.
     */
    void spendFor(UUID orderId, String bookingReference);

    /**
     * The order died: give the hold back.
     *
     * <p>Idempotent, and a no-op for an order that held nothing — which is most of them.
     */
    void releaseFor(UUID orderId, String why);
}
