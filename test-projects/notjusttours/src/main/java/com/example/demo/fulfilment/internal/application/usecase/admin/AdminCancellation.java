package com.example.demo.fulfilment.internal.application.usecase.admin;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationTerms;
import com.example.demo.shared.domain.money.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * The office's cancellation — one act that carries the whole decision: what is called off, on what money
 * terms, why, and the words for both sides.
 *
 * <p>This is the business-shaped surface the admin endpoints speak, sitting ABOVE the single-purpose use
 * cases rather than beside them: "cancel free of charge for weather" is one decision to the person making
 * it, and making them chain an adjustment, a cancellation and a note through three calls would let the
 * middle one fail alone. Here the settlement, the record and the refund events commit in one save.
 *
 * <p>Three modes, agreed with the product owner:
 * <ul>
 *   <li>{@link Mode#BY_POLICY} — the frozen ladder decides both sides, exactly as a customer cancellation
 *       would settle. The supplier options and the borne-by flag are refused in this mode: policy means the
 *       policy decides, and a half-overridden ladder is neither.</li>
 *   <li>{@link Mode#FREE_OF_CHARGE} — everything the customer stands at goes back, per service, so it works
 *       on a multi-ride transfer too. The supplier side is the admin's choice (released by default).</li>
 *   <li>{@link Mode#CUSTOM} — the admin types the exact refund. Only where exactly one service settles;
 *       validated against the standing figure before anything moves.</li>
 * </ul>
 */
public interface AdminCancellation {

    /** Call the whole purchase off — every standing service settles on the command's terms. */
    void cancelBooking(String bookingReference, Command command);

    /** Drop one ride of a transfer booking; the others stand. Whether anything was called off. */
    boolean cancelRide(String bookingReference, UUID rideId, Command command);

    /** Drop an excursion's pickup; the trip stands. Whether anything was called off. */
    boolean cancelPickup(String bookingReference, Command command);

    /** How the customer side of the money is decided. */
    enum Mode {

        /** The frozen ladder decides — the ordinary cancellation, recorded under its tier. */
        BY_POLICY,

        /** Everything back, per service. */
        FREE_OF_CHARGE,

        /** An exact figure, typed by the admin. Single-service cancels only. */
        CUSTOM
    }

    /**
     * The whole decision in one object.
     *
     * @param mode                  how the customer side is decided
     * @param customRefund          the exact refund — required in {@link Mode#CUSTOM}, refused elsewhere
     * @param supplierCharge        what the supplier is still owed — {@code null} means released;
     *                              refused in {@link Mode#BY_POLICY}, where the ladder decides
     * @param supplierChargeAmount  the exact supplier figure — required with
     *                              {@link CancellationTerms.SupplierCharge#AMOUNT}, refused elsewhere
     * @param refundBorneBySupplier whether the supplier eats the refund (a chargeback) rather than the
     *                              platform — refused in {@link Mode#BY_POLICY}
     * @param reason                the structured why — what the customer reads in their own language
     * @param note                  the operator's own words, for colleagues; never shown to the customer
     * @param supplierNote          why the supplier side looks like this — charged or not, the grounds
     * @param adminId               who decided
     */
    record Command(
            Mode mode,
            Money customRefund,
            CancellationTerms.SupplierCharge supplierCharge,
            Money supplierChargeAmount,
            boolean refundBorneBySupplier,
            CancellationReason reason,
            String note,
            String supplierNote,
            UUID adminId) {

        public Command {
            Objects.requireNonNull(mode, "an admin cancellation always names its mode");
            Objects.requireNonNull(reason, "an admin cancellation always carries a reason");
            Objects.requireNonNull(adminId, "an admin cancellation always names who decided");
        }
    }
}
