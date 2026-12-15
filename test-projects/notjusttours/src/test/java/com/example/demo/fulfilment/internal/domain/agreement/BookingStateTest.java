package com.example.demo.fulfilment.internal.domain.agreement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.fulfilment.internal.domain.agreement.BookingState.Status;
import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationRequest;
import com.example.demo.fulfilment.internal.domain.money.AdjustmentOutcome;
import com.example.demo.fulfilment.internal.domain.money.MoneyAdjustment;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.fulfilment.internal.domain.service.ServiceOperation;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * The state machine's whole shape, asserted move by move — above all that {@code BLOCKED} is a one-way
 * door. Accounting freezes a booking the moment supplier money moves against its figures; if a refactor
 * quietly adds an exit from {@code BLOCKED}, figures money was paid against become editable again. No
 * admin surface can express an unblock today ({@code StatusAction} has no such verb), so this table is
 * the only guard that notices.
 */
class BookingStateTest {

    private static final Instant AT = Instant.parse("2026-08-01T10:00:00Z");
    private static final UUID BY = UUID.randomUUID();

    private static BookingState in(Status status) {
        return BookingState.of(status, AT, null, BY);
    }

    // ── the full canMoveTo truth table ───────────────────────────────────────────────────────

    @Test
    void openMayCloseOrBlockAndNothingElse() {
        BookingState open = in(Status.OPEN);
        assertThat(open.canMoveTo(Status.OPEN)).isFalse();
        assertThat(open.canMoveTo(Status.CLOSED)).isTrue();
        assertThat(open.canMoveTo(Status.BLOCKED)).isTrue();
    }

    @Test
    void closedMayReopenOrBlockAndNothingElse() {
        BookingState closed = in(Status.CLOSED);
        assertThat(closed.canMoveTo(Status.OPEN)).isTrue();
        assertThat(closed.canMoveTo(Status.CLOSED)).isFalse();
        assertThat(closed.canMoveTo(Status.BLOCKED)).isTrue();
    }

    @Test
    void blockedIsTerminalNothingIsReachable() {
        BookingState blocked = in(Status.BLOCKED);
        for (Status to : Status.values()) {
            assertThat(blocked.canMoveTo(to))
                    .as("BLOCKED -> %s must be refused", to)
                    .isFalse();
        }
    }

    @Test
    void nullsAndSelfMovesAreRefusedNotErrors() {
        assertThat(in(Status.OPEN).canMoveTo(null)).isFalse();
        assertThat(BookingState.of(null, AT, null, BY).canMoveTo(Status.CLOSED)).isFalse();
    }

    // ── moveTo carries the refusal as empty, and the step as a fresh stamp ───────────────────

    @Test
    void moveToIsEmptyExactlyWhereTheTableRefuses() {
        assertThat(in(Status.BLOCKED).moveTo(Status.OPEN, AT, null, BY)).isEmpty();
        assertThat(in(Status.BLOCKED).moveTo(Status.CLOSED, AT, null, BY)).isEmpty();
        assertThat(in(Status.OPEN).moveTo(Status.OPEN, AT, null, BY)).isEmpty();
    }

    @Test
    void aLegalMoveCarriesTheNewStamp() {
        Instant later = AT.plusSeconds(3600);
        UUID operator = UUID.randomUUID();
        BookingState moved = in(Status.CLOSED).moveTo(Status.BLOCKED, later, "supplier payment", operator)
                .orElseThrow();
        assertThat(moved.status()).isEqualTo(Status.BLOCKED);
        assertThat(moved.at()).isEqualTo(later);
        assertThat(moved.note()).isEqualTo("supplier payment");
        assertThat(moved.by()).isEqualTo(operator);
    }

    // ── blockForPayment: finance's entry is stricter than the hand freeze ────────────────────

    @Nested
    class BlockForPayment {

        @Test
        void freezesAClosedBooking() {
            TestBooking booking = TestBooking.in(Status.CLOSED);
            booking.blockForPayment(AT, BY);
            assertThat(booking.state().status()).isEqualTo(Status.BLOCKED);
        }

        @Test
        void refusesAnOpenBookingItsFiguresAreNotFinal() {
            TestBooking booking = TestBooking.in(Status.OPEN);
            assertThatThrownBy(() -> booking.blockForPayment(AT, BY))
                    .isInstanceOf(BookingException.StatusChangeNotAllowed.class)
                    .hasMessageContaining("CLOSED");
            assertThat(booking.state().status()).isEqualTo(Status.OPEN);
        }

        @Test
        void isIdempotentOnAnAlreadyBlockedBooking() {
            TestBooking booking = TestBooking.in(Status.BLOCKED);
            booking.blockForPayment(AT, BY);
            assertThat(booking.state().status()).isEqualTo(Status.BLOCKED);
        }
    }

    /**
     * The smallest concrete booking this package can mint — {@code blockForPayment} is the parent's own
     * method and consults nothing beneath the booking, so the kinds' machinery would only be noise here.
     */
    private static class TestBooking extends Booking {

        static TestBooking in(Status status) {
            TestBooking booking = new TestBooking();
            booking.id = UUID.randomUUID();
            booking.reference = BookingReference.of("BKG-TEST01");
            booking.ownerId = UUID.randomUUID();
            booking.agreementStatus = AgreementStatus.LIVE;
            booking.state = BookingState.of(status, AT, null, BY);
            return booking;
        }

        @Override
        public BookingKind kind() {
            return BookingKind.EXCURSION;
        }

        @Override
        public void open(Instant at, UUID operatorId) {
            moveWorkTo(Status.OPEN, at, null, operatorId);
        }

        @Override
        public void close(Instant at, UUID operatorId) {
            moveWorkTo(Status.CLOSED, at, null, operatorId);
        }

        @Override
        public void block(Instant at, UUID operatorId) {
            moveWorkTo(Status.BLOCKED, at, null, operatorId);
        }

        @Override
        public OperationOutcome operate(UUID serviceId, ServiceOperation op) {
            throw new UnsupportedOperationException("not under test");
        }

        @Override
        public AdjustmentOutcome adjust(UUID serviceId, MoneyAdjustment adjustment) {
            throw new UnsupportedOperationException("not under test");
        }

        @Override
        public void cancel(LocalDateTime now, CancellationRequest request) {
            throw new UnsupportedOperationException("not under test");
        }
    }
}
