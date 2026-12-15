package com.example.demo.promocode;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.promocode.PromoCodeProvider.Discount;
import com.example.demo.promocode.PromoCodeProvider.Failure;
import com.example.demo.promocode.PromoCodeProvider.Request;
import com.example.demo.promocode.internal.application.PartnerHandler;
import com.example.demo.promocode.internal.application.PromoCodeHandler;
import com.example.demo.promocode.internal.application.RedeemPromoCodeHandler;
import com.example.demo.promocode.internal.application.TravelAgencyHandler;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.promocode.internal.queries.PromoCodeQueriesHandler;
import com.example.demo.promocode.internal.queries.PromoCodeView;
import com.example.demo.shared.domain.Result;
import com.example.demo.supplier.ServiceType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * The promocode module end to end: agency → worker → printed batch → resolution through the public
 * {@link PromoCodeProvider} port (happy path plus every {@link Failure}), case-insensitive lookup, and
 * idempotent redemption recording flipping a single-use code to {@code FULLY_REDEEMED}.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class PromoCodeModuleIntegrationTest {

    private static final UUID ADMIN = UUID.randomUUID();
    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    TravelAgencyHandler agencies;

    @Autowired
    PartnerHandler partners;

    @Autowired
    PromoCodeHandler promoCodes;

    @Autowired
    RedeemPromoCodeHandler redemptions;

    @Autowired
    PromoCodeProvider provider;

    @Autowired
    PromoCodeRepository repository;

    @Autowired
    PromoCodeRedemptionRepository redemptionRepository;

    @Autowired
    PromoCodeQueriesHandler queries;

    private static Request request(String code) {
        return new Request(code, DEPARTURE, "09:00", TODAY, UUID.randomUUID(), ServiceType.EXCURSIONS);
    }

    private static Failure failureOf(Result<Discount, Failure> result) {
        return result.fold(success -> null, failure -> failure);
    }

    @Test
    void aWorkerBatchResolvesToItsDiscountAndShowsUpInTheAgencyViews() {
        UUID agencyId = agencies.create(new TravelAgencyHandler.CreateAgency(
                "Sunny Tours GmbH", "Frau Sonne", null, "office@sunny.example", null, ADMIN));
        UUID workerId = partners.createWorker(new PartnerHandler.CreateWorker(
                agencyId, "Mona Worker", null, null, ADMIN));

        UUID batchId = promoCodes.generateBatch(new PromoCodeHandler.GenerateBatch(
                workerId, 3, 15, null, null, null, null, null, null, null, "spring flyer", ADMIN));

        List<PromoCodeView> batch = queries.batch(batchId);
        assertThat(batch).hasSize(3).allSatisfy(view -> {
            assertThat(view.partnerId()).isEqualTo(workerId);
            assertThat(view.partnerName()).isEqualTo("Mona Worker");
            assertThat(view.percentage()).isEqualTo(15);
        });

        Result<Discount, Failure> result = provider.discountFor(request(batch.get(0).code()));
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getSuccess().orElseThrow().percentage()).isEqualTo(15);

        assertThat(queries.listAgencies(true))
                .anySatisfy(agency -> {
                    assertThat(agency.id()).isEqualTo(agencyId);
                    assertThat(agency.workerCount()).isEqualTo(1);
                });
    }

    @Test
    void lookupIsCaseInsensitive() {
        promoCodes.create(new PromoCodeHandler.CreateCode("SPRING-25", 25, null, null, null, null,
                null, null, null, null, null, ADMIN));

        assertThat(provider.discountFor(request("  spring-25 ")).isSuccess()).isTrue();
    }

    @Test
    void anUnknownCodeIsNotFound() {
        assertThat(failureOf(provider.discountFor(request("NO-SUCH-CODE")))).isEqualTo(Failure.CODE_NOT_FOUND);
    }

    @Test
    void aDeactivatedCodeIsRejected() {
        PromoCodeHandler.CreatedCode created = promoCodes.create(new PromoCodeHandler.CreateCode(
                "GONE-25", 25, null, null, null, null, null, null, null, null, null, ADMIN));
        promoCodes.deactivate(created.id(), ADMIN);

        assertThat(failureOf(provider.discountFor(request("GONE-25")))).isEqualTo(Failure.DEACTIVATED);
    }

    @Test
    void everyRestrictionRejectsWithItsSpecificFailure() {
        // Booking window entirely in the future.
        promoCodes.create(new PromoCodeHandler.CreateCode("WINDOW-1", 10, null, null,
                TODAY.plusDays(5), TODAY.plusDays(10), null, null, null, null, null, ADMIN));
        assertThat(failureOf(provider.discountFor(request("WINDOW-1")))).isEqualTo(Failure.OUTSIDE_BOOKING_WINDOW);

        // Travel range that misses the departure.
        promoCodes.create(new PromoCodeHandler.CreateCode("TRAVEL-1", 10, DEPARTURE.plusDays(1),
                DEPARTURE.plusDays(20), null, null, null, null, null, null, null, ADMIN));
        assertThat(failureOf(provider.discountFor(request("TRAVEL-1")))).isEqualTo(Failure.TRAVEL_DATE_NOT_COVERED);

        // Restricted to TRANSFERS, booking is EXCURSIONS.
        promoCodes.create(new PromoCodeHandler.CreateCode("TRANS-1", 10, null, null, null, null,
                ServiceType.TRANSFERS, null, null, null, null, ADMIN));
        assertThat(failureOf(provider.discountFor(request("TRANS-1")))).isEqualTo(Failure.WRONG_SERVICE_TYPE);

        // Restricted to one supplier, booking carries another. Saved via the repository directly: the
        // admin path validates supplier ids against the supplier module, and none is seeded here.
        repository.save(PromoCode.create("SUP-ONLY-1", 10, null, null, null, null, null,
                UUID.randomUUID(), null, null, null, null, ADMIN));
        assertThat(failureOf(provider.discountFor(request("SUP-ONLY-1")))).isEqualTo(Failure.WRONG_SUPPLIER);
    }

    @Test
    void recordingARedemptionCountsOncePerOrderAndExhaustsASingleUseCode() {
        PromoCodeHandler.CreatedCode created = promoCodes.create(new PromoCodeHandler.CreateCode(
                "ONCE-25", 25, null, null, null, null, null, null, 1, null, null, ADMIN));
        assertThat(provider.discountFor(request("ONCE-25")).isSuccess()).isTrue();

        UUID orderId = UUID.randomUUID();
        redemptions.record(created.id(), orderId);
        redemptions.record(created.id(), orderId); // replayed confirmation — must not double-count

        assertThat(repository.findById(created.id()).orElseThrow().redeemedCount()).isEqualTo(1);
        assertThat(failureOf(provider.discountFor(request("ONCE-25")))).isEqualTo(Failure.FULLY_REDEEMED);
    }

    @Test
    void aSecondOrderRedeemingAnExhaustedCodeIsAuditedButCannotPushTheCountPastItsCap() {
        // D1/A1: eligibility is checked at apply time, hours before payment triggers the redemption, so two orders
        // can both hold a single-use code's last slot and both pay. The count used to be an unguarded
        // read-modify-write, so it sailed straight past maxRedemptions.
        PromoCodeHandler.CreatedCode created = promoCodes.create(new PromoCodeHandler.CreateCode(
                "CAP-10", 10, null, null, null, null, null, null, 1, null, null, ADMIN));

        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        redemptions.record(created.id(), first);
        redemptions.record(created.id(), second); // a different order, arriving after the cap was reached

        // The count stops at the cap — it is the guard now, not a running tally.
        assertThat(repository.findById(created.id()).orElseThrow().redeemedCount()).isEqualTo(1);
        // ...but both orders are on record: each customer really did pay with the discount applied.
        assertThat(redemptionRepository.existsByOrderId(first)).isTrue();
        assertThat(redemptionRepository.existsByOrderId(second)).isTrue();
    }

    @Test
    void redeemingADeactivatedCodeIsAuditedWithoutCountingIt() {
        PromoCodeHandler.CreatedCode created = promoCodes.create(new PromoCodeHandler.CreateCode(
                "GONE-10", 10, null, null, null, null, null, null, null, null, null, ADMIN));
        promoCodes.deactivate(created.id(), ADMIN);

        UUID orderId = UUID.randomUUID();
        redemptions.record(created.id(), orderId);

        assertThat(repository.findById(created.id()).orElseThrow().redeemedCount()).isZero();
        assertThat(redemptionRepository.existsByOrderId(orderId)).isTrue();
    }
}
