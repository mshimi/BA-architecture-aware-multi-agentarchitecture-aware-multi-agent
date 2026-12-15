package com.example.demo.fulfilment.internal.domain.service;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Something an operator does to one sold thing, as a value.
 *
 * <p>Every one of these used to be a method on {@code Trip} <em>and</em> a method on {@code Ride} — the same
 * verb written twice, roughly seven hundred lines between them, each copy free to drift from the other. As
 * values they are written once, and each kind holds only a routing table that says which value object answers
 * for which case.
 *
 * <p><strong>Sealed on purpose.</strong> Adding an eighth operation makes the compiler walk you to every
 * routing table that does not handle it, which is the one guarantee a pile of methods could never give.
 *
 * <p>Kind-agnostic by construction: nothing here mentions a trip, a ride or a departure. An operation that
 * genuinely only makes sense for one kind belongs in that kind's own command — see
 * {@code transfer.RideOperation} for the two that do.
 *
 * <p>Every case carries {@code at}, {@code by} and {@code role} because every one of them is a thing a person
 * did, and a booking that cannot say who did what is not auditable.
 */
public sealed interface ServiceOperation {

    /** When it was done. */
    Instant at();

    /** Who did it — {@code null} where the system did. */
    UUID by();

    /** In what capacity. */
    ActorRole role();

    /**
     * Move the conversation with the supplier one step — the ladder is {@link SupplierState}'s, not this
     * command's, so an illegal step is refused there rather than validated here.
     */
    record MoveSupplier(SupplierState.Status to, String note, Instant at, UUID by, ActorRole role)
            implements ServiceOperation {
    }

    /**
     * It ran and the customer received it.
     *
     * <p>Only recordable once its moment has passed: what happened on a trip is knowable only after the trip.
     * {@code now} is what that is judged against — a local time, like the service's own start, and separate
     * from {@code at}, which is when somebody wrote it down.
     */
    record Complete(String note, java.time.LocalDateTime now, Instant at, UUID by, ActorRole role)
            implements ServiceOperation {
    }

    /**
     * It stood ready and the customer did not come.
     *
     * <p>Carries both money figures because neither derives from anything: the service RAN, so no cancellation
     * tier is in force and there is no ladder to consult. {@code null} on either side means the default — the
     * customer keeps paying, the supplier keeps being paid — and a refund here is a decision somebody made,
     * which is exactly why it is recorded beside who made it.
     *
     * <p>Gated on the moment exactly as {@link Complete} is: the same rule reads the same way for somebody who
     * came and somebody who did not, and neither can be reported before there was anything to report.
     */
    record MarkNoShow(Money refundToCustomer, Money stillOwedToSupplier, String note,
                      java.time.LocalDateTime now, Instant at, UUID by, ActorRole role)
            implements ServiceOperation {
    }

    /**
     * Correct one checkout answer — a misspelt surname, a passport number that was wrong.
     *
     * <p>Carries {@code now} as well as {@code at} because the two are different questions. {@code at} is when
     * this was done, for the audit; {@code now} is what the frozen {@code AmendmentRule}'s cut-off is measured
     * against, and that cut-off is a LOCAL time hanging off the service's own start.
     *
     * <p><strong>The window binds the customer, not the office.</strong> {@code role} decides: a
     * {@code CUSTOMER} is held to what was frozen at checkout, because that is the promise they booked under.
     * Anyone else is correcting a record rather than making an amendment — a misspelt surname reaches the
     * office the evening before departure far more often than the day it was booked, and a passport number can
     * be wrong long after the boat has sailed. Refusing them would not protect anything; it would move the
     * correction into a phone call and leave the booking saying something untrue.
     */
    record AnswerBookingField(String code, int participantIndex, String value, java.time.LocalDateTime now,
                              Instant at, UUID by, ActorRole role) implements ServiceOperation {
    }


    /**
     * Record the collection time.
     *
     * <p>The one case the two kinds answer differently, and the reason each keeps its own routing table rather
     * than sharing one: an excursion's collection time lives on the pickup hanging off the trip, a ride's lives
     * on the ride itself. Same command, same meaning, two places to put the answer.
     */
    record SetPickupTime(LocalTime time, String note, Instant at, UUID by, ActorRole role)
            implements ServiceOperation {
    }

    /**
     * The moved collection time has been seen and handled — {@code ADJUSTED} reads {@code SET} again, and
     * the "tell the customer again" queue clears. Routed to the same place as {@link SetPickupTime} on each
     * kind. A time nobody moved acknowledges as a no-op — "was already so" is an answer, not an error.
     */
    record AcknowledgePickupChange(String note, Instant at, UUID by, ActorRole role)
            implements ServiceOperation {
    }
}
