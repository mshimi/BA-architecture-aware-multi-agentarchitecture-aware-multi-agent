package com.example.demo.fulfilment.internal.web.customer;

import com.example.demo.fulfilment.internal.application.usecase.excursion.CancelExcursionBooking;
import com.example.demo.fulfilment.internal.application.usecase.excursion.ChangeExcursionBookingForm;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's actions on their own EXCURSION booking — the write-side sibling of
 * {@link CustomerBookingController} (which stays read-only). Kind-scoped under {@code /excursions} so the
 * transfer actions live in their own controller ({@link TransferBookingCustomerController}) without the two
 * fighting over one route space.
 *
 * <p>Every action is owner-scoped exactly like the reads: a reference that is not this customer's must answer
 * 404, indistinguishable from one that does not exist. Refusals are mapped by
 * {@link com.example.demo.fulfilment.internal.web.FulfilmentExceptionAdvice} — 409 for a transfer reference
 * on these routes, 422 for a window that has closed.
 */
@RestController("fulfilmentExcursionBookingCustomerController")
@RequestMapping("/api/customer/fulfilment/bookings/excursions")
@Validated
class ExcursionBookingCustomerController {

    private final CancelExcursionBooking cancelBooking;
    private final ChangeExcursionBookingForm changeForm;

    ExcursionBookingCustomerController(CancelExcursionBooking cancelBooking,
            ChangeExcursionBookingForm changeForm) {
        this.cancelBooking = cancelBooking;
        this.changeForm = changeForm;
    }

    /** The whole-booking cancellation request — the customer may say why, never must. */
    record CancellationRequest(String note) {
    }

    /**
     * Cancel the whole excursion booking, per the policy frozen at checkout. The body carries at most a
     * note: the refund is computed server-side from the tier still met, never sent by the client.
     * Owner-scoped (a foreign or unknown reference is 404 alike); a booking past its window or no longer
     * held is 422. Answers 204 with no body — the client re-reads the booking for the new truth (status,
     * refund, closed actions).
     */
    @PostMapping("/{reference}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelExcursionBooking(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @RequestBody(required = false) CancellationRequest request) {
        cancelBooking.cancel(reference, customer.id(), request == null ? null : request.note());
    }

    /**
     * Cancel ONLY the hotel pickup bought alongside the excursion — the trip itself stands and the customer
     * makes their own way to the meeting point. Owner-scoped and departure-gated like the whole cancellation;
     * a pickup sold {@code REQUIRED} refuses (422 — cancelling the whole booking is then still open), and its
     * refund lands as store credit through the same {@code CustomerOwedMoney} path. Answers 204 whether or
     * not anything stood to cancel — asking twice is a question already answered, and the client re-reads the
     * booking for the truth.
     */
    @PostMapping("/{reference}/cancellation/transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelPickupForExcursion(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference) {
        cancelBooking.cancelPickup(reference, customer.id());
    }

    /** One corrected answer of the trip's form — the question itself never changes. */
    record FormAnswer(@NotBlank String code, int participantIndex, String value) {
    }

    record BookingFormRequest(@NotEmpty List<FormAnswer> answers) {
    }

    /**
     * Restate answers on the trip's booking form — all land or none do. Each answer is gated by the frozen
     * amendment rule the customer booked under (the detail view's {@code details.amendment.allowed}); a shut
     * window or an unknown question refuses the lot with 422 and the backend's own sentence.
     */
    @PostMapping("/{reference}/booking-form")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeBookingForm(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @RequestBody BookingFormRequest request) {
        List<ChangeExcursionBookingForm.Answer> answers = request.answers().stream()
                .map(answer -> new ChangeExcursionBookingForm.Answer(answer.code(),
                        answer.participantIndex(), answer.value()))
                .toList();
        changeForm.change(reference, answers, customer.id());
    }
}
