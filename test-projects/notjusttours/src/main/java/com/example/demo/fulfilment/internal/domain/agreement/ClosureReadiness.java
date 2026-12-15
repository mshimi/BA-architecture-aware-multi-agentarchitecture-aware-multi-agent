package com.example.demo.fulfilment.internal.domain.agreement;

/**
 * Something that can say whether it is finished.
 *
 * <p>A capability rather than a type: it says what the holder can do, not what it is. A trip implements it, a
 * ride implements it, and {@code Rides} implements it on behalf of all of them — so a booking asks one question
 * and never has to know whether the answer came from one service or four.
 *
 * <p>Narrow on purpose. A collaborator that only needs to know whether something is finished depends on this
 * instead of on the whole entity, and so cannot reach the money or the state while it is there.
 */
public interface ClosureReadiness {

    /**
     * Report anything unfinished into {@code checker}. Report nothing when there is nothing outstanding.
     *
     * <p>Note the shape: it does not RETURN whether it is ready. It tells the checker what is wrong, and the
     * checker decides what that adds up to. That is what lets four rides answer into one report without
     * anybody merging booleans.
     */
    void checkClosable(ClosureChecker checker);
}
