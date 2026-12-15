package com.example.demo.finance.internal.domain.cost;

import java.math.BigDecimal;
import java.util.Collection;

/**
 * Why a supplier payment could not move forward. Sealed so adding a refusal stops the build at the web
 * advice until somebody decides what the accountant is told.
 */
public sealed class CostException extends RuntimeException {

    private CostException(String message) {
        super(message);
    }

    /** Some selected cost ids do not exist. */
    public static final class UnknownCosts extends CostException {
        public UnknownCosts(Collection<String> ids) {
            super("no cost exists for " + String.join(", ", ids));
        }
    }

    /** A selected cost is not waiting to be paid. */
    public static final class NotPayable extends CostException {
        public NotPayable(String bookingReference, CostStatus status) {
            super("a cost of " + bookingReference + " is " + status + " — only PAYABLE costs can start payment");
        }
    }

    /** A selected cost has no payment underway to confirm. */
    public static final class NotInPayment extends CostException {
        public NotInPayment(String bookingReference, CostStatus status) {
            super("a cost of " + bookingReference + " is " + status
                    + " — only costs IN_PAYMENT can be confirmed paid");
        }
    }

    /** One transfer pays one supplier in one currency — never a mix. */
    public static final class MixedSuppliersOrCurrencies extends CostException {
        public MixedSuppliersOrCurrencies() {
            super("one payment covers one supplier in one currency — the selection mixes them");
        }
    }

    /** The external transfer id is already recorded — one transfer, one record. */
    public static final class DuplicateTransaction extends CostException {
        public DuplicateTransaction(String transactionId) {
            super("transfer " + transactionId + " is already recorded — one transfer, one payment record");
        }
    }

    /** The entered supplier-currency amount does not match what the selected costs owe. */
    public static final class AmountMismatch extends CostException {
        public AmountMismatch(BigDecimal expected, BigDecimal entered, String currency) {
            super("the selected costs owe " + expected + " " + currency + " but " + entered + " " + currency
                    + " was entered — the selection or the transfer is wrong");
        }
    }

    /** Fulfilment refused to freeze a booking — its figures are not final. */
    public static final class BookingNotBlockable extends CostException {
        public BookingNotBlockable(String bookingReference, String why) {
            super("booking " + bookingReference + " cannot be frozen for payment — " + why);
        }
    }

    /** Deductions swallow the whole batch — nothing positive would leave the account. */
    public static final class NothingToTransfer extends CostException {
        public NothingToTransfer(BigDecimal total, String currency) {
            super("the selected costs and adjustments come to " + total + " " + currency
                    + " — nothing positive to transfer; hold a deduction back for a later batch");
        }
    }
}
