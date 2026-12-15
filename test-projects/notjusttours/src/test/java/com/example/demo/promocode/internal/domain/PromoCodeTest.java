package com.example.demo.promocode.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.promocode.PromoCodeProvider.Failure;
import com.example.demo.supplier.ServiceType;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The {@link PromoCode} factory invariants, the full {@link PromoCode#checkEligibility} rule matrix
 * (including the fixed check order), redemption counting, and the {@link Codes} value helpers.
 */
class PromoCodeTest {

    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final LocalDate DEPARTURE = LocalDate.of(2026, 8, 15);
    private static final LocalDate BOOKED_ON = LocalDate.of(2026, 7, 20);

    /** A code with no restrictions at all. */
    private static PromoCode openCode() {
        return PromoCode.create("SUMMER25", 25, null, null, null, null, null, null, null, null, null, null, ADMIN);
    }

    // ── factory validation ───────────────────────────────────────────────────

    @Test
    void rejectsPercentageOutsideOneToHundred() {
        assertThatThrownBy(() -> PromoCode.create("X123", 0, null, null, null, null, null, null, null, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidPercentage.class);
        assertThatThrownBy(() -> PromoCode.create("X123", 101, null, null, null, null, null, null, null, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidPercentage.class);
    }

    @Test
    void rejectsHalfSetOrInvertedWindows() {
        assertThatThrownBy(() -> PromoCode.create("X123", 10, DEPARTURE, null, null, null, null, null, null, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidWindow.class);
        assertThatThrownBy(() -> PromoCode.create("X123", 10, null, null, null, BOOKED_ON, null, null, null, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidWindow.class);
        assertThatThrownBy(() -> PromoCode.create("X123", 10, DEPARTURE, DEPARTURE.minusDays(1), null, null, null, null, null, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidWindow.class);
    }

    @Test
    void rejectsAMaxRedemptionsBelowOne() {
        assertThatThrownBy(() -> PromoCode.create("X123", 10, null, null, null, null, null, null, 0, null, null, null, ADMIN))
                .isInstanceOf(PromoCodeException.InvalidMaxRedemptions.class);
    }

    // ── eligibility matrix ───────────────────────────────────────────────────

    @Test
    void anUnrestrictedActiveCodeApplies() {
        assertThat(openCode().checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now())).isEmpty();
    }

    @Test
    void aDeactivatedCodeIsRejectedFirst() {
        PromoCode code = PromoCode.create("X123", 10, DEPARTURE.plusDays(30), DEPARTURE.plusDays(40),
                null, null, ServiceType.TRANSFERS, UUID.randomUUID(), null, null, null, null, ADMIN);
        code.deactivate(ADMIN);
        // Everything else would also fail — DEACTIVATED must win (first rule in the documented order).
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.DEACTIVATED);
    }

    @Test
    void bookingOutsideTheBookingWindowIsRejected() {
        PromoCode code = PromoCode.create("X123", 10, null, null, BOOKED_ON.plusDays(1), BOOKED_ON.plusDays(10),
                null, null, null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.OUTSIDE_BOOKING_WINDOW);
    }

    @Test
    void aDepartureOutsideTheTravelRangeIsRejected() {
        PromoCode code = PromoCode.create("X123", 10, DEPARTURE.plusDays(1), DEPARTURE.plusDays(30),
                null, null, null, null, null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.TRAVEL_DATE_NOT_COVERED);
    }

    @Test
    void windowBoundsAreInclusive() {
        PromoCode code = PromoCode.create("X123", 10, DEPARTURE, DEPARTURE, BOOKED_ON, BOOKED_ON,
                null, null, null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now())).isEmpty();
    }

    @Test
    void aDifferentServiceTypeIsRejected() {
        PromoCode code = PromoCode.create("X123", 10, null, null, null, null, ServiceType.TRANSFERS,
                null, null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.WRONG_SERVICE_TYPE);
    }

    @Test
    void aDifferentSupplierIsRejected() {
        PromoCode code = PromoCode.create("X123", 10, null, null, null, null, null, UUID.randomUUID(),
                null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.WRONG_SUPPLIER);
    }

    @Test
    void bookingWindowIsCheckedBeforeTravelDateAndServiceType() {
        // All three rules fail — the booking-window failure must be the one reported.
        PromoCode code = PromoCode.create("X123", 10, DEPARTURE.plusDays(1), DEPARTURE.plusDays(30),
                BOOKED_ON.plusDays(1), BOOKED_ON.plusDays(10), ServiceType.TRANSFERS, null, null, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.OUTSIDE_BOOKING_WINDOW);
    }

    @Test
    void aFullyRedeemedCodeIsRejectedAndCountsRedemptions() {
        PromoCode code = PromoCode.create("X123", 10, null, null, null, null, null, null, 2, null, null, null, ADMIN);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now())).isEmpty();

        code.countRedemptionInMemory();
        assertThat(code.redeemedCount()).isEqualTo(1);
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now())).isEmpty();

        code.countRedemptionInMemory();
        assertThat(code.checkEligibility(DEPARTURE, BOOKED_ON, SUPPLIER, ServiceType.EXCURSIONS, java.time.Instant.now()))
                .contains(Failure.FULLY_REDEEMED);
    }

    @Test
    void deactivateIsOneWay() {
        PromoCode code = openCode();
        assertThat(code.deactivate(ADMIN)).isTrue();
        assertThat(code.deactivate(ADMIN)).isFalse();
        assertThat(code.isActive()).isFalse();
        assertThat(code.deactivatedAt()).isNotNull();
    }

    // ── code values ──────────────────────────────────────────────────────────

    @Test
    void normalizeUppercasesAndTrims() {
        assertThat(Codes.normalize("  summer25 ")).isEqualTo("SUMMER25");
        assertThat(Codes.normalize(null)).isNull();
    }

    @Test
    void customCodesAreValidatedAfterNormalization() {
        assertThat(Codes.requireCustom("summer-25")).isEqualTo("SUMMER-25");
        assertThatThrownBy(() -> Codes.requireCustom("ab")).isInstanceOf(PromoCodeException.InvalidCode.class);
        assertThatThrownBy(() -> Codes.requireCustom("has space")).isInstanceOf(PromoCodeException.InvalidCode.class);
        assertThatThrownBy(() -> Codes.requireCustom(null)).isInstanceOf(PromoCodeException.InvalidCode.class);
    }

    @Test
    void generatedCodesUseThePrintableAlphabet() {
        for (int i = 0; i < 100; i++) {
            String code = Codes.generate();
            assertThat(code).hasSize(8).matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
        }
    }
}
