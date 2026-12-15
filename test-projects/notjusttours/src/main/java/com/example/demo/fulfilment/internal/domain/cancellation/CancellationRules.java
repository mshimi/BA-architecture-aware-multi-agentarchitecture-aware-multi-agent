package com.example.demo.fulfilment.internal.domain.cancellation;

import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Whether something may be cancelled at all — the three questions asked before any figure is worked out.
 *
 * <p>Stateless: every method takes what it judges and returns an answer. It holds no entity and mutates
 * nothing, which is what lets a trip and a ride — two classes that share no supertype — be judged by the same
 * rules rather than by two copies that drift.
 *
 * <p><strong>Two of the three are refusals and one is not.</strong> Asking to cancel something already
 * cancelled is a caller whose question has already been answered: nothing moves, and that is not an error.
 * Asking to cancel something that ran, or that was superseded, is a caller who is wrong about the world — and
 * silence there would let a booking close itself as cancelled over a service that was delivered and paid for.
 *
 * <p>The refusals throw nothing themselves. They return a verdict and the caller raises its own kind's
 * exception, because this class must not learn whether it is being asked about a trip or a ride.
 */
public final class CancellationRules {

    private CancellationRules() {
    }

    /**
     * Already called off — the first answer stands and nothing should move.
     *
     * <p>The caller returns quietly rather than throwing. Cancellation reaches services through events and
     * operator screens alike, and both can legitimately ask twice.
     */
    public static boolean alreadyCancelled(CustomerState state) {
        return state != null && state.is(CustomerState.Status.CANCELLED);
    }

    /**
     * Whether the customer still holds it, which is the only state a cancellation starts from.
     *
     * <p>{@code COMPLETED}, {@code NO_SHOW} and {@code SUPERSEDED} are outcomes a cancellation cannot undo:
     * the first two happened, and the third moved the obligation to another service that carries it now.
     */
    public static boolean stillHeld(CustomerState state) {
        return state != null && state.isConfirmed();
    }

    /**
     * Whether the day has already gone by.
     *
     * <p><strong>Judged by DAY, never by the clock.</strong> A trip that left at 08:00 is still cancellable at
     * 18:00 the same day — an operator reconciles a day as a day, and a morning departure and an evening cruise
     * are both "today". Yesterday's is past that point: recording it as a cancellation would say it never took
     * place, which settles the money the wrong way on both sides when what actually needs recording is a
     * delivery outcome.
     *
     * <p>An undatable service is never past — nothing can judge what has no day. That is deliberate: refusing
     * it would block the one case where a correction is most likely to be needed.
     */
    public static boolean dayHasPassed(LocalDate serviceDay, LocalDateTime now) {
        return serviceDay != null && now != null && serviceDay.isBefore(now.toLocalDate());
    }

    /**
     * What share comes back, given the policy in force and the moment of asking.
     *
     * <p>No policy at all reads the same as no tier still open: nothing comes back. A service sold without
     * terms is fully non-refundable, which is the safe default — the alternative would refund in full on a
     * missing field.
     */
    public static int refundPercent(CancellationPolicy policy, LocalDateTime now) {
        return policy == null ? 0 : policy.refundPercentAt(now);
    }
}
