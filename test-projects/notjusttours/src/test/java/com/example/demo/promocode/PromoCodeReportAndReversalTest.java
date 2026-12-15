package com.example.demo.promocode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.promocode.PromoCodeProvider.Discount;
import com.example.demo.promocode.PromoCodeProvider.Failure;
import com.example.demo.promocode.PromoCodeProvider.Request;
import com.example.demo.promocode.internal.application.PromoCodeHandler;
import com.example.demo.promocode.internal.application.RedeemPromoCodeHandler;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.promocode.internal.queries.PromoCodeReport.CodeDetailReport;
import com.example.demo.promocode.internal.queries.PromoCodeReport.CodeReportRow;
import com.example.demo.promocode.internal.queries.PromoCodeReportQueriesHandler;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * The targeting rules, redemption reversal and the report, end to end through the real ports.
 *
 * <p>Every assertion here is about something the estate report is read to answer: who could use a code, whether
 * a use still stands after a cancellation, and what the code actually gave away.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class PromoCodeReportAndReversalTest {

    private static final UUID ADMIN = UUID.randomUUID();
    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    PromoCodeHandler promoCodes;

    @Autowired
    RedeemPromoCodeHandler redemptions;

    @Autowired
    PromoCodeProvider provider;

    @Autowired
    PromoCodeRepository repository;

    @Autowired
    PromoCodeReportQueriesHandler reports;

    /** A plain request for {@code code} by nobody in particular — the guest shape. */
    private static Request guest(String code) {
        return new Request(code, DEPARTURE, "09:00", TODAY, UUID.randomUUID(), ServiceType.EXCURSIONS);
    }

    private static Request from(String code, UUID customerId, BigDecimal lineTotal) {
        return new Request(code, DEPARTURE, "09:00", TODAY, UUID.randomUUID(), ServiceType.EXCURSIONS,
                customerId, lineTotal, Currency.EUR);
    }

    private static Failure failureOf(Result<Discount, Failure> result) {
        return result.fold(success -> null, failure -> failure);
    }

    private UUID createTargeted(String code, PromoCodeHandler.Targeting targeting) {
        return promoCodes.create(new PromoCodeHandler.CreateCode(code, 20, null, null, null, null, null,
                null, null, null, null, ADMIN, targeting)).id();
    }

    // ── customer scoping ─────────────────────────────────────────────────────

    @Test
    void aCustomerScopedCodeServesItsOwnerAndRefusesEverybodyElse() {
        UUID mine = UUID.randomUUID();
        UUID yours = UUID.randomUUID();
        createTargeted("MINE-20", new PromoCodeHandler.Targeting(Set.of(mine), null, null, null, null));

        assertThat(provider.discountFor(from("MINE-20", mine, null)).isSuccess()).isTrue();
        assertThat(failureOf(provider.discountFor(from("MINE-20", yours, null))))
                .isEqualTo(Failure.NOT_FOR_THIS_CUSTOMER);
    }

    @Test
    void aGuestIsToldToSignInRatherThanThatTheCodeIsNotTheirs() {
        // The distinction is the whole point: SIGN_IN_REQUIRED has a fix the visitor can act on right now,
        // while NOT_FOR_THIS_CUSTOMER would send somebody who does own the code away for good.
        createTargeted("NAMED-20", new PromoCodeHandler.Targeting(
                Set.of(UUID.randomUUID()), null, null, null, null));

        assertThat(failureOf(provider.discountFor(guest("NAMED-20")))).isEqualTo(Failure.SIGN_IN_REQUIRED);
    }

    @Test
    void aScopedCodeIsOneUseEachAndTheSecondAttemptIsRefused() {
        UUID customer = UUID.randomUUID();
        UUID codeId = createTargeted("ONCE-20",
                new PromoCodeHandler.Targeting(Set.of(customer), null, null, null, null));

        assertThat(provider.discountFor(from("ONCE-20", customer, null)).isSuccess()).isTrue();
        redemptions.record(codeId, UUID.randomUUID(), customer, new BigDecimal("9.00"), Currency.EUR);

        assertThat(failureOf(provider.discountFor(from("ONCE-20", customer, null))))
                .isEqualTo(Failure.ALREADY_USED_BY_CUSTOMER);
    }

    @Test
    void aScheduledCodeIsNotYetActiveUntilItsMoment() {
        createTargeted("SOON-20", new PromoCodeHandler.Targeting(
                Set.of(), Instant.now().plusSeconds(3600), null, null, null));

        assertThat(failureOf(provider.discountFor(guest("SOON-20")))).isEqualTo(Failure.NOT_YET_ACTIVE);
    }

    @Test
    void aMinimumSpendRejectsATooSmallBasketAndAcceptsALargerOne() {
        createTargeted("SPEND-20", new PromoCodeHandler.Targeting(
                Set.of(), null, new BigDecimal("100.00"), null, Currency.EUR));

        assertThat(failureOf(provider.discountFor(from("SPEND-20", null, new BigDecimal("40.00")))))
                .isEqualTo(Failure.BELOW_MINIMUM_SPEND);
        assertThat(provider.discountFor(from("SPEND-20", null, new BigDecimal("150.00"))).isSuccess()).isTrue();
    }

    @Test
    void aCapAboveTheMinimumSpendIsAnOrdinaryConfiguration() {
        // "Spend €50 or more, 20% off, up to €100 off" — the everyday capped promo. It must not be refused
        // merely because the ceiling is the larger of the two numbers; they answer different questions.
        UUID codeId = createTargeted("CAPPED-20", new PromoCodeHandler.Targeting(
                Set.of(), null, new BigDecimal("50.00"), new BigDecimal("100.00"), Currency.EUR));

        Result<Discount, Failure> result = provider.discountFor(from("CAPPED-20", null, new BigDecimal("80.00")));
        assertThat(result.isSuccess()).isTrue();
        Discount discount = result.getSuccess().orElseThrow();
        assertThat(discount.hasCap()).isTrue();
        assertThat(discount.maxDiscountAmount()).isEqualByComparingTo("100.00");
        assertThat(repository.findById(codeId).orElseThrow().maxDiscountAmount())
                .isEqualByComparingTo("100.00");
    }

    // ── reversal ─────────────────────────────────────────────────────────────

    @Test
    void reversingACancelledOrderGivesTheUseBackToTheCodeAndTheCustomer() {
        UUID customer = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID codeId = createTargeted("BACK-20",
                new PromoCodeHandler.Targeting(Set.of(customer), null, null, null, null));

        redemptions.record(codeId, orderId, customer, new BigDecimal("12.00"), Currency.EUR);
        assertThat(repository.findById(codeId).orElseThrow().redeemedCount()).isEqualTo(1);
        assertThat(failureOf(provider.discountFor(from("BACK-20", customer, null))))
                .isEqualTo(Failure.ALREADY_USED_BY_CUSTOMER);

        redemptions.reverse(orderId);

        assertThat(repository.findById(codeId).orElseThrow().redeemedCount()).isEqualTo(0);
        assertThat(provider.discountFor(from("BACK-20", customer, null)).isSuccess()).isTrue();
    }

    @Test
    void reversalIsIdempotentAndHarmlessForAnOrderThatUsedNoCode() {
        UUID orderId = UUID.randomUUID();
        UUID codeId = createTargeted("TWICE-20", PromoCodeHandler.Targeting.none());
        redemptions.record(codeId, orderId, null, new BigDecimal("5.00"), Currency.EUR);

        redemptions.reverse(orderId);
        redemptions.reverse(orderId);
        // A second reversal must not hand back a slot it already returned — cancellation events arrive
        // at-least-once, so the guard lives here rather than in every caller.
        assertThat(repository.findById(codeId).orElseThrow().redeemedCount()).isEqualTo(0);

        redemptions.reverse(UUID.randomUUID());
    }

    @Test
    void aReversedRedemptionStillShowsInTheReportRatherThanVanishing() {
        UUID codeId = createTargeted("HIST-20", PromoCodeHandler.Targeting.none());
        UUID kept = UUID.randomUUID();
        UUID cancelled = UUID.randomUUID();

        redemptions.record(codeId, kept, UUID.randomUUID(), new BigDecimal("10.00"), Currency.EUR);
        redemptions.record(codeId, cancelled, UUID.randomUUID(), new BigDecimal("4.00"), Currency.EUR);
        redemptions.reverse(cancelled);

        CodeDetailReport report = reports.code(codeId).orElseThrow();
        assertThat(report.summary().standingRedemptions()).isEqualTo(1);
        assertThat(report.summary().reversedRedemptions()).isEqualTo(1);
        assertThat(report.summary().discountGiven())
                .singleElement()
                .satisfies(total -> {
                    assertThat(total.currency()).isEqualTo(Currency.EUR);
                    assertThat(total.amount()).isEqualByComparingTo("10.00");
                });
        assertThat(report.summary().discountReversed())
                .singleElement()
                .satisfies(total -> assertThat(total.amount()).isEqualByComparingTo("4.00"));
        assertThat(report.redemptions()).hasSize(2);
        assertThat(report.redemptions()).filteredOn(line -> !line.stands()).hasSize(1);
    }

    // ── the report ───────────────────────────────────────────────────────────

    @Test
    void theReportKeepsCurrenciesApartRatherThanSummingThem() {
        UUID codeId = createTargeted("MIXED-20", PromoCodeHandler.Targeting.none());
        redemptions.record(codeId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("10.00"), Currency.EUR);
        redemptions.record(codeId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("25.00"), Currency.USD);

        CodeReportRow row = reports.code(codeId).orElseThrow().summary();
        assertThat(row.discountGiven()).hasSize(2);
        assertThat(row.discountGiven()).extracting(total -> total.currency())
                .containsExactlyInAnyOrder(Currency.EUR, Currency.USD);
    }

    @Test
    void theReportCountsRedemptionsItCannotPutAMoneyValueOn() {
        // The legacy two-argument record captures no amount. The report must say so rather than quietly
        // reporting a money total that covers fewer uses than the count beside it.
        UUID codeId = createTargeted("BLIND-20", PromoCodeHandler.Targeting.none());
        redemptions.record(codeId, UUID.randomUUID());
        redemptions.record(codeId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("7.00"), Currency.EUR);

        CodeReportRow row = reports.code(codeId).orElseThrow().summary();
        assertThat(row.standingRedemptions()).isEqualTo(2);
        assertThat(row.redemptionsWithoutAmount()).isEqualTo(1);
        assertThat(row.discountGiven()).singleElement()
                .satisfies(total -> assertThat(total.amount()).isEqualByComparingTo("7.00"));
    }

    @Test
    void aNeverUsedCodeStillGetsARowWithZeroes() {
        UUID codeId = createTargeted("UNUSED-20", PromoCodeHandler.Targeting.none());

        CodeReportRow row = reports.code(codeId).orElseThrow().summary();
        assertThat(row.standingRedemptions()).isZero();
        assertThat(row.reversedRedemptions()).isZero();
        assertThat(row.discountGiven()).isEmpty();
        assertThat(row.firstRedeemedAt()).isNull();
        assertThat(row.usedPercent()).isNull();

        assertThat(reports.estate(new PromoCodeReportQueriesHandler.ReportFilter(null, null, null, null, null))
                .codes())
                .anySatisfy(reported -> assertThat(reported.id()).isEqualTo(codeId));
    }

    @Test
    void theEstateReportRanksTheCodesThatWorkedFirst() {
        UUID quiet = createTargeted("QUIET-20", PromoCodeHandler.Targeting.none());
        UUID busy = createTargeted("BUSY-20", PromoCodeHandler.Targeting.none());
        redemptions.record(busy, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("3.00"), Currency.EUR);
        redemptions.record(busy, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("3.00"), Currency.EUR);

        var codes = reports.estate(
                new PromoCodeReportQueriesHandler.ReportFilter(null, null, null, null, null)).codes();
        int busyAt = indexOf(codes, busy);
        int quietAt = indexOf(codes, quiet);
        assertThat(busyAt).isLessThan(quietAt);
    }

    @Test
    void theWindowNarrowsTheUseFiguresButNeverHidesACode() {
        UUID codeId = createTargeted("AUG-20", PromoCodeHandler.Targeting.none());
        redemptions.record(codeId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("10.00"), Currency.EUR);
        Instant anHourAgo = Instant.now().minusSeconds(3600);

        CodeReportRow inside = estateRow(codeId,
                new PromoCodeReportQueriesHandler.ReportFilter(null, null, null, anHourAgo, null));
        assertThat(inside.standingRedemptions()).isEqualTo(1);
        assertThat(inside.discountGiven()).singleElement()
                .satisfies(total -> assertThat(total.amount()).isEqualByComparingTo("10.00"));

        // A window that ends before the use: the figures go to zero, but the code keeps its row —
        // "this code did nothing in the period" is a finding, not a reason to disappear.
        CodeReportRow outside = estateRow(codeId,
                new PromoCodeReportQueriesHandler.ReportFilter(null, null, null, null, anHourAgo));
        assertThat(outside.standingRedemptions()).isZero();
        assertThat(outside.discountGiven()).isEmpty();
        assertThat(outside.firstRedeemedAt()).isNull();
    }

    @Test
    void aBackwardsWindowIsRefused() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> new PromoCodeReportQueriesHandler.ReportFilter(
                null, null, null, now, now.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private CodeReportRow estateRow(UUID codeId, PromoCodeReportQueriesHandler.ReportFilter filter) {
        return reports.estate(filter).codes().stream()
                .filter(row -> row.id().equals(codeId))
                .findFirst().orElseThrow();
    }

    @Test
    void theReportShowsHowManyCustomersACodeIsReservedFor() {
        UUID codeId = createTargeted("PAIR-20", new PromoCodeHandler.Targeting(
                Set.of(UUID.randomUUID(), UUID.randomUUID()), null, null, null, null));

        assertThat(reports.code(codeId).orElseThrow().summary().reservedForCustomers()).isEqualTo(2);
    }

    @Test
    void anUnknownCodeHasNoReport() {
        assertThat(reports.code(UUID.randomUUID())).isEmpty();
    }

    private static int indexOf(java.util.List<CodeReportRow> rows, UUID codeId) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).id().equals(codeId)) {
                return i;
            }
        }
        return -1;
    }
}
