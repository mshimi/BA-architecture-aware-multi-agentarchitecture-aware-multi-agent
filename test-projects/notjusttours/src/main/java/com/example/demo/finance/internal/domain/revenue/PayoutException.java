package com.example.demo.finance.internal.domain.revenue;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.UUID;

/**
 * Why a payout could not be recorded. Sealed so adding a refusal stops the build at the web advice until
 * somebody decides what the accountant is told — each message is written for the person at the screen.
 */
public sealed class PayoutException extends RuntimeException {

    private PayoutException(String message) {
        super(message);
    }

    /** The external transfer id is already recorded — one transfer, one record. */
    public static final class DuplicateTransaction extends PayoutException {
        public DuplicateTransaction(String transactionId) {
            super("transfer " + transactionId + " is already recorded — one transfer, one payout record");
        }
    }

    /** Some selected bookings have no revenue at all. */
    public static final class UnknownBookings extends PayoutException {
        public UnknownBookings(Collection<String> references) {
            super("no revenue exists for " + String.join(", ", references));
        }
    }

    /** A selected revenue was already brought home by another transfer. */
    public static final class AlreadyCollected extends PayoutException {
        public AlreadyCollected(String reference, UUID payoutId) {
            super("the revenue of " + reference + " was already collected (payout " + payoutId + ")");
        }
    }

    /** A selected revenue has no recorded EUR net — an amount nobody recorded cannot be reconciled. */
    public static final class Unreconcilable extends PayoutException {
        public Unreconcilable(String reference) {
            super("the revenue of " + reference + " has no recorded EUR net and cannot be reconciled — "
                    + "exclude it or record its settlement first");
        }
    }

    /** The entered amount does not match what the selected revenues should bring. */
    public static final class AmountMismatch extends PayoutException {
        public AmountMismatch(BigDecimal expected, BigDecimal entered) {
            super("the selected bookings should bring " + expected + " EUR but " + entered
                    + " EUR was entered — the selection or the transfer is wrong");
        }
    }
}
