package com.example.demo.fulfilment.internal.web.customer;

import com.example.demo.fulfilment.internal.application.usecase.transfer.CancelTransferBooking;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeBookingForm;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeFlightDetails;
import com.example.demo.fulfilment.internal.domain.transfer.RideOperation;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's actions on their own TRANSFER booking — the write-side sibling of
 * {@link CustomerBookingController} (which stays read-only), kind-scoped under {@code /transfers} beside
 * {@link ExcursionBookingCustomerController}.
 *
 * <p>A transfer booking is rides, and each ride is separately cancellable (a return can fall while the
 * outbound stands) — so the ride actions address one leg, and the whole-booking action closes everything
 * still standing at once. Every action is owner-scoped: a foreign reference answers 404, indistinguishable
 * from a missing one. Refusals map through
 * {@link com.example.demo.fulfilment.internal.web.FulfilmentExceptionAdvice} — 409 for an excursion
 * reference on these routes, 422 for a gate that refused (a moment passed, a window closed).
 *
 * <p>Every mutation answers 204 with no body — the client re-reads the booking for the new truth.
 */
@RestController("fulfilmentTransferBookingCustomerController")
@RequestMapping("/api/customer/fulfilment/bookings/transfers")
@Validated
class TransferBookingCustomerController {

    private final CancelTransferBooking cancelBooking;
    private final ChangeFlightDetails changeFlight;
    private final ChangeBookingForm changeForm;

    TransferBookingCustomerController(CancelTransferBooking cancelBooking, ChangeFlightDetails changeFlight,
            ChangeBookingForm changeForm) {
        this.cancelBooking = cancelBooking;
        this.changeFlight = changeFlight;
        this.changeForm = changeForm;
    }

    /** The whole-booking cancellation request — the customer may say why, never must. */
    record CancellationRequest(String note) {
    }

    /**
     * Cancel ONE ride of the booking — the other leg (if any) stands untouched. Owner-scoped (404), the
     * ride's own moment gates the traveller (422 once it has passed), and the leg settles by its own frozen
     * ladder — its refund lands as store credit in that ride's own currency.
     */
    @PostMapping("/{reference}/rides/{rideId}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelRide(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @PathVariable UUID rideId,
            @RequestBody(required = false) CancellationRequest request) {
        cancelBooking.cancelRide(reference, rideId, customer.id(),
                request == null ? null : request.note());
    }

    /**
     * Cancel the whole transfer booking — every ride still standing falls together, each refunded by its
     * own frozen tier ladder in its own currency. Refused (422) once any standing leg's moment has passed —
     * what happened to it is a delivery outcome for ops, not the traveller's to undo.
     */
    @PostMapping("/{reference}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelWholeTransferBooking(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @RequestBody(required = false) CancellationRequest request) {
        cancelBooking.cancel(reference, customer.id(), request == null ? null : request.note());
    }

    /**
     * @param flightNumber the new flight
     * @param airport      the far end — where it comes from (arrival) or goes to (departure)
     * @param flightMoment the landing to meet, or the takeoff to beat
     */
    record FlightChangeRequest(@NotBlank String flightNumber, String airport,
            @NotNull LocalDateTime flightMoment) {
    }

    /**
     * The flight moved — restate it on one ride. Only a drive from or to an airport has a flight (422
     * otherwise), and the customer loses the action 12 hours before the drive — after that, the office.
     */
    @PostMapping("/{reference}/rides/{rideId}/flight")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeFlightDetails(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @PathVariable UUID rideId,
            @RequestBody FlightChangeRequest request) {
        changeFlight.changeAsCustomer(reference, rideId, request.flightNumber(), request.airport(),
                request.flightMoment(), customer.id());
    }

    /** One corrected answer of the ride's form — the question itself never changes. */
    record FormAnswer(@NotBlank String code, int participantIndex, String value) {
    }

    record BookingFormRequest(@NotEmpty List<FormAnswer> answers) {
    }

    /**
     * Restate answers on one ride's booking form — all land or none do (an unknown question or traveller
     * slot refuses the lot with 422). Same 12-hour window as the flight change.
     */
    @PostMapping("/{reference}/rides/{rideId}/booking-form")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeBookingForm(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @PathVariable UUID rideId,
            @RequestBody BookingFormRequest request) {
        List<RideOperation.ChangeBookingForm.Answer> answers = request.answers().stream()
                .map(answer -> new RideOperation.ChangeBookingForm.Answer(answer.code(),
                        answer.participantIndex(), answer.value()))
                .toList();
        changeForm.changeAsCustomer(reference, rideId, answers, customer.id());
    }
}
