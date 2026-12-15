package com.example.demo.credit.internal.application;

import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * Money a customer is owed, put back where it came from.
 *
 * <p>One act, not two, because the two halves have to agree. The part they paid by card comes back as a
 * refundable lot that never expires; the part they paid with credit goes back onto the very lots it was taken
 * from, keeping their source — so a goodwill gift returns as goodwill and cannot be cashed out. Split across
 * two calls, a failure between them would either double the refund or lose half of it.
 */
public interface RefundOwedMoney {

    void refund(Owed owed);

    /**
     * A debt as fulfilment states it.
     *
     * @param owedId the debt's identity, minted once by the event and replayed byte for byte — the whole act
     *               is keyed on it, so a redelivery refunds nothing twice
     * @param orderId the order that bought the booking, which is what the spend was recorded against.
     *                {@code null} on a booking made before the link was stored: the credit part then comes
     *                back as a fresh lot, the way it always did
     * @param amount what is owed, always positive
     * @param ofWhichWasCredit how much of {@code amount} was originally paid with credit rather than a card
     */
    record Owed(UUID owedId, UUID customerId, UUID orderId, String bookingReference, Money amount,
            Money ofWhichWasCredit, UUID by, String reason) {
    }
}
