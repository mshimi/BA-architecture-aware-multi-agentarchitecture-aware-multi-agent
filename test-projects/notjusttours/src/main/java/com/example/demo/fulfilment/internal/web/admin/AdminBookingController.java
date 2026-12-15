package com.example.demo.fulfilment.internal.web.admin;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.application.usecase.admin.AdminCancellation;
import com.example.demo.fulfilment.internal.application.usecase.booking.StatusManagement;
import com.example.demo.fulfilment.internal.application.usecase.excursion.ChangeMeetingPoint;
import com.example.demo.fulfilment.internal.application.usecase.service.AdjustMoney;
import com.example.demo.fulfilment.internal.application.usecase.service.OperateService;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeBookingForm;
import com.example.demo.fulfilment.internal.application.usecase.transfer.ChangeFlightDetails;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationTerms;
import com.example.demo.fulfilment.internal.domain.excursion.MeetingPoint;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.transfer.RideOperation;
import com.example.demo.fulfilment.internal.queries.admin.AdminBoardReader;
import com.example.demo.fulfilment.internal.queries.admin.AdminBoardView;
import com.example.demo.fulfilment.internal.queries.admin.AdminBookingReader;
import com.example.demo.fulfilment.internal.queries.admin.AdminBookingRowView;
import com.example.demo.fulfilment.internal.queries.admin.AdminBookingStatsView;
import com.example.demo.fulfilment.internal.queries.admin.AdminBookingView;
import com.example.demo.fulfilment.internal.queries.admin.TripVersionsReader;
import com.example.demo.fulfilment.internal.queries.admin.TripVersionsView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.web.PageClamp;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The office's whole surface over fulfilment — the reads (list, boards, detail) and every action, at
 * {@code /api/admin/fulfilment}. <strong>Business-shaped, not use-case-shaped:</strong> one POST carries
 * one decision as the admin makes it. The cancellation endpoint is the clearest case — mode, money,
 * supplier side, reason and notes in one body, composed by {@link AdminCancellation} so the settlement
 * and its records commit together. Everything else maps onto the existing single-purpose use cases.
 *
 * <p>Every mutation answers 204 — the client re-reads the booking for the new truth. Refusals map
 * through {@link com.example.demo.fulfilment.internal.web.FulfilmentExceptionAdvice}: 404 unknown
 * reference, 409 wrong kind, 422 for every gate (a moment not passed, a window closed, terms that do
 * not fit).
 */
@RestController("fulfilmentAdminBookingController")
@RequestMapping("/api/admin/fulfilment")
@Validated
class AdminBookingController {

    private final AdminBookingReader bookings;
    private final AdminBoardReader boards;
    private final AdminCancellation cancellation;
    private final StatusManagement status;
    private final OperateService operations;
    private final AdjustMoney money;
    private final ChangeMeetingPoint meetingPoint;
    private final ChangeFlightDetails flight;
    private final ChangeBookingForm bookingForm;
    private final TripVersionsReader tripVersions;

    AdminBookingController(AdminBookingReader bookings, AdminBoardReader boards,
            AdminCancellation cancellation, StatusManagement status, OperateService operations,
            AdjustMoney money, ChangeMeetingPoint meetingPoint, ChangeFlightDetails flight,
            ChangeBookingForm bookingForm, TripVersionsReader tripVersions) {
        this.bookings = bookings;
        this.boards = boards;
        this.cancellation = cancellation;
        this.status = status;
        this.operations = operations;
        this.money = money;
        this.meetingPoint = meetingPoint;
        this.flight = flight;
        this.bookingForm = bookingForm;
        this.tripVersions = tripVersions;
    }

    // ── reads ───────────────────────────────────────────────────────────────────────────────

    /** The searchable list — every filter optional, newest bookings first. */
    @GetMapping("/bookings")
    Page<AdminBookingRowView> list(@CurrentAdmin UserRole.AdminRole admin,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) BookingKind kind,
            @RequestParam(required = false) BookingState.Status workStatus,
            @RequestParam(required = false) AgreementStatus agreementStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookedTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return bookings.search(q, kind, workStatus, agreementStatus, bookedFrom, bookedTo,
                PageClamp.page(page), PageClamp.size(size));
    }

    /** The list's headline chips — counts over the whole table. */
    @GetMapping("/bookings/stats")
    AdminBookingStatsView stats(@CurrentAdmin UserRole.AdminRole admin) {
        return bookings.stats();
    }

    /** One booking, the whole truth. */
    @GetMapping("/bookings/{reference}")
    AdminBookingView detail(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference) {
        return bookings.find(reference)
                .orElseThrow(() -> new BookingException.BookingNotFound(reference));
    }

    /**
     * The trip's recorded revisions as a change timeline, newest first — what moved between consecutive
     * audit snapshots, never the whole trip again. Excursions only (409 for a transfer); recorded from the
     * day the audit went live, so an older trip legitimately answers fewer revisions than its version
     * counter.
     */
    @GetMapping("/bookings/{reference}/trip-versions")
    TripVersionsView tripVersions(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference) {
        return tripVersions.versions(reference);
    }

    /** The excursion day board — {@code from} defaults to today, an absent {@code to} means the future. */
    @GetMapping("/trips")
    AdminBoardView.Board<AdminBoardView.TripRow> trips(@CurrentAdmin UserRole.AdminRole admin,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Set<SupplierState.Status> supplierStatus,
            @RequestParam(required = false) Set<CustomerState.Status> customerStatus,
            @RequestParam(required = false) String q) {
        return boards.trips(from, to, supplierStatus, customerStatus, q);
    }

    /** The drives day board — same window rules as the trips board. */
    @GetMapping("/rides")
    AdminBoardView.Board<AdminBoardView.RideRow> rides(@CurrentAdmin UserRole.AdminRole admin,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Set<SupplierState.Status> supplierStatus,
            @RequestParam(required = false) Set<CustomerState.Status> customerStatus,
            @RequestParam(required = false) String q) {
        return boards.rides(from, to, supplierStatus, customerStatus, q);
    }

    // ── the composite cancellation ──────────────────────────────────────────────────────────

    /** An amount in a named currency — never implied by context. */
    record MoneyRequest(@NotNull BigDecimal amount, @NotNull Currency currency) {

        Money toMoney() {
            return Money.of(amount, currency);
        }
    }

    /**
     * The whole cancellation decision in one body. {@code mode} decides the customer side
     * (BY_POLICY / FREE_OF_CHARGE / CUSTOM with {@code refund}); {@code supplierCharge} the supplier
     * side (absent = released); {@code refundBorneBySupplier} who eats the refund. BY_POLICY takes no
     * money fields at all — the ladder decides both sides.
     */
    record CancelRequest(
            @NotNull AdminCancellation.Mode mode,
            MoneyRequest refund,
            CancellationTerms.SupplierCharge supplierCharge,
            MoneyRequest supplierChargeAmount,
            boolean refundBorneBySupplier,
            @NotNull CancellationReason reason,
            String note,
            String supplierNote) {

        AdminCancellation.Command toCommand(UUID adminId) {
            return new AdminCancellation.Command(mode,
                    refund == null ? null : refund.toMoney(),
                    supplierCharge,
                    supplierChargeAmount == null ? null : supplierChargeAmount.toMoney(),
                    refundBorneBySupplier, reason, note, supplierNote, adminId);
        }
    }

    /** Cancel the whole booking on the decided terms — every standing service settles together. */
    @PostMapping("/bookings/{reference}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelBooking(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @RequestBody @Validated CancelRequest request) {
        cancellation.cancelBooking(reference, request.toCommand(admin.id()));
    }

    /** Cancel ONE ride on the decided terms; the others stand. */
    @PostMapping("/bookings/{reference}/rides/{rideId}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelRide(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID rideId, @RequestBody @Validated CancelRequest request) {
        cancellation.cancelRide(reference, rideId, request.toCommand(admin.id()));
    }

    /** Cancel an excursion's pickup on the decided terms; the trip stands. */
    @PostMapping("/bookings/{reference}/pickup/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelPickup(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @RequestBody @Validated CancelRequest request) {
        cancellation.cancelPickup(reference, request.toCommand(admin.id()));
    }

    // ── the work state ──────────────────────────────────────────────────────────────────────

    /** What may be done to the work: close it, reopen it, or freeze it for good. */
    enum StatusAction {
        CLOSE, OPEN, BLOCK
    }

    record StatusRequest(@NotNull StatusAction action) {
    }

    /**
     * Move the work — CLOSE hands the money to accounting, OPEN takes it back, BLOCK is permanent.
     * A close on a booking with anything still standing refuses (422) naming what stands.
     */
    @PostMapping("/bookings/{reference}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeStatus(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @RequestBody @Validated StatusRequest request) {
        switch (request.action()) {
            case CLOSE -> status.close(reference, admin.id());
            case OPEN -> status.open(reference, admin.id());
            case BLOCK -> status.block(reference, admin.id());
        }
    }

    // ── service outcomes ────────────────────────────────────────────────────────────────────

    /**
     * No-show with the money in the admin's hands: absent figures mean the customer keeps paying and
     * the supplier is owed in full (the service RAN); zero or partial figures are the special deal.
     */
    record NoShowRequest(MoneyRequest refundToCustomer, MoneyRequest stillOwedToSupplier, String note) {
    }

    @PostMapping("/bookings/{reference}/services/{serviceId}/no-show")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markNoShow(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody(required = false) NoShowRequest request) {
        operations.markNoShow(reference, serviceId,
                request == null || request.refundToCustomer() == null ? null
                        : request.refundToCustomer().toMoney(),
                request == null || request.stillOwedToSupplier() == null ? null
                        : request.stillOwedToSupplier().toMoney(),
                request == null ? null : request.note(), admin.id());
    }

    record NoteRequest(String note) {
    }

    /** The service ran and the customer was on it. Refused before its moment has passed. */
    @PostMapping("/bookings/{reference}/services/{serviceId}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody(required = false) NoteRequest request) {
        operations.complete(reference, serviceId, request == null ? null : request.note(), admin.id());
    }

    // ── the supplier conversation ───────────────────────────────────────────────────────────

    record SupplierStatusRequest(@NotNull SupplierState.Status to, String note) {
    }

    /** One step of the supplier ladder — an illegal step refuses with the ladder's own words. */
    @PostMapping("/bookings/{reference}/services/{serviceId}/supplier-status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void moveSupplier(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody @Validated SupplierStatusRequest request) {
        operations.moveSupplier(reference, serviceId, request.to(), request.note(), admin.id());
    }

    // ── the paperwork ───────────────────────────────────────────────────────────────────────



    record PickupTimeRequest(@NotNull LocalTime time, String note) {
    }

    /** Record the collection time the supplier organised — a second set lands ADJUSTED. */
    @PostMapping("/bookings/{reference}/services/{serviceId}/pickup-time")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setPickupTime(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody @Validated PickupTimeRequest request) {
        operations.setPickupTime(reference, serviceId, request.time(), request.note(), admin.id());
    }

    /** The moved time has been seen and handled — ADJUSTED reads SET again. */
    @PostMapping("/bookings/{reference}/services/{serviceId}/pickup-time/acknowledgement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void acknowledgePickupChange(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody(required = false) NoteRequest request) {
        operations.acknowledgePickupChange(reference, serviceId,
                request == null ? null : request.note(), admin.id());
    }

    // ── the money ───────────────────────────────────────────────────────────────────────────

    /** The four shapes of restating a service's worth — kept apart for the audit's sake. */
    enum MoneyKind {
        SET_SALES, SET_COST, REDUCE_COST, COMPENSATE
    }

    record MoneyAdjustRequest(@NotNull MoneyKind kind, @NotNull MoneyRequest amount,
            @NotBlank String reason) {
    }

    /**
     * Restate one service's money — the reason is mandatory, the booking's totals and histories move
     * in the same act, and a downward sales move on a paid booking raises the customer's credit.
     */
    @PostMapping("/bookings/{reference}/services/{serviceId}/money")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adjustMoney(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody @Validated MoneyAdjustRequest request) {
        Money amount = request.amount().toMoney();
        switch (request.kind()) {
            case SET_SALES -> money.setSales(reference, serviceId, amount, request.reason(), admin.id());
            case SET_COST -> money.setCost(reference, serviceId, amount, request.reason(), admin.id());
            case REDUCE_COST -> money.reduceCost(reference, serviceId, amount, request.reason(), admin.id());
            case COMPENSATE -> money.compensate(reference, serviceId, amount, request.reason(), admin.id());
        }
    }

    // ── kind-shaped edits ───────────────────────────────────────────────────────────────────

    record MeetingPointRequest(Translated<String> description, String address) {
    }

    /** Move where the group forms — refused while a pickup stands (cancel that first, it has money). */
    @PostMapping("/bookings/{reference}/meeting-point")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeMeetingPoint(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @RequestBody @Validated MeetingPointRequest request) {
        meetingPoint.change(reference, MeetingPoint.of(request.description(), request.address()),
                admin.id());
    }

    record FlightChangeRequest(@NotBlank String flightNumber, String airport,
            @NotNull LocalDateTime flightMoment) {
    }

    /** The flight moved — the office is never gated by the 12-hour window. */
    @PostMapping("/bookings/{reference}/rides/{rideId}/flight")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeFlight(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID rideId, @RequestBody @Validated FlightChangeRequest request) {
        flight.change(reference, rideId, request.flightNumber(), request.airport(),
                request.flightMoment(), admin.id(), ActorRole.ADMIN);
    }

    record FormAnswer(@NotBlank String code, int participantIndex, String value) {
    }

    record BookingFormRequest(@NotEmpty List<FormAnswer> answers) {
    }

    /** Restate a ride's whole form — all answers land or none do; the office bypasses the window. */
    @PostMapping("/bookings/{reference}/rides/{rideId}/booking-form")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeBookingForm(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID rideId, @RequestBody @Validated BookingFormRequest request) {
        List<RideOperation.ChangeBookingForm.Answer> answers = request.answers().stream()
                .map(answer -> new RideOperation.ChangeBookingForm.Answer(answer.code(),
                        answer.participantIndex(), answer.value()))
                .toList();
        bookingForm.change(reference, rideId, answers, admin.id(), ActorRole.ADMIN);
    }

    /** Correct ONE answer on an excursion's frozen question set — the office is not window-gated. */
    @PostMapping("/bookings/{reference}/services/{serviceId}/answers")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answerBookingField(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String reference,
            @PathVariable UUID serviceId, @RequestBody @Validated AnswerRequest request) {
        operations.answerBookingField(reference, serviceId, request.code(), request.participantIndex(),
                request.value(), admin.id(), ActorRole.ADMIN);
    }

    record AnswerRequest(@NotBlank String code, int participantIndex, String value) {
    }
}
