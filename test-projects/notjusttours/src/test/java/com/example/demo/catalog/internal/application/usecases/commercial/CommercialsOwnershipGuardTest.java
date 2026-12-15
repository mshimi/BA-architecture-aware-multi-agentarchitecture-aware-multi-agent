package com.example.demo.catalog.internal.application.usecases.commercial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.CommercialExcursion;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * CC-1: the commercials write base now has the supplier-ownership guard its Javadoc used to promise (and used to
 * excuse with a claim that had gone stale — the domain read it said it was waiting for already existed).
 *
 * <p>Every commercials write is still admin-path-gated only, so the guard has no production caller yet. It landed
 * ahead of the first supplier-facing commercials endpoint on purpose: that is the moment its absence turns into a
 * cross-tenant write, and by then the wiring looks correct. These tests are what keep the semantics — including
 * <em>not-found rather than forbidden</em> — from drifting in the meantime.
 */
class CommercialsOwnershipGuardTest {

    private static final UUID EXCURSION = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    /** The minimum {@link CommercialExcursion} the guard needs: an id and an owning supplier. */
    private record StubExcursion(UUID id, UUID supplierId) implements CommercialExcursion {

        @Override
        public String slug() {
            return "stub";
        }

        @Override
        public ExcursionType type() {
            return ExcursionType.SHARED;
        }

        @Override
        public Currency currency() {
            return Currency.EUR;
        }

        @Override
        public boolean isPublished() {
            return true;
        }

        @Override
        public TransferRequirement transferRequirement() {
            return TransferRequirement.UNAVAILABLE;
        }

        @Override
        public com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode confirmationMode() {
            return com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode.INSTANT;
        }

        @Override
        public com.example.demo.catalog.internal.domain.excursion.PaxRange paxRange() {
            return com.example.demo.catalog.internal.domain.excursion.PaxRange.defaultRange();
        }

        @Override
        public com.example.demo.catalog.internal.domain.excursion.ChildAdmission childAdmission() {
            return com.example.demo.catalog.internal.domain.excursion.ChildAdmission.defaultAdmission();
        }

        @Override
        public Optional<AreaTransfer> areaTransfer(UUID areaId) {
            return Optional.empty();
        }

        @Override
        public List<AreaTransfer> areaTransfers() {
            return List.of();
        }

        @Override
        public Optional<ChildrenPolicy> excursionChildrenPolicy() {
            return Optional.empty();
        }

        @Override
        public Optional<ChildrenPolicy> transferChildrenPolicy() {
            return Optional.empty();
        }

        @Override
        public Optional<CancellationPolicy> cancellationPolicy() {
            return Optional.empty();
        }
    }

    /** Serves one aggregate, owned by {@link #OWNER}. */
    private static final class OneAggregateRepository implements ExcursionCommercialsRepository {

        @Override
        public ExcursionCommercials save(ExcursionCommercials commercials) {
            return commercials;
        }

        @Override
        public Optional<ExcursionCommercials> findById(UUID excursionId) {
            return findByIdForEdit(excursionId);
        }

        @Override
        public Optional<ExcursionCommercials> findByIdForEdit(UUID excursionId) {
            return EXCURSION.equals(excursionId)
                    ? Optional.of(new ExcursionCommercials(new StubExcursion(EXCURSION, OWNER),
                            List.of(), List.of(), List.of(), List.of(), null))
                    : Optional.empty();
        }

        @Override
        public Optional<ExcursionCommercials> findBySlug(String slug) {
            return Optional.empty();
        }
    }

    /** Exposes the protected guard the concrete write use cases will call. */
    private static final class Probe extends CommercialsUseCase<UUID, UUID> {

        Probe() {
            super(new OneAggregateRepository(), event -> { });
        }

        @Override
        public Result<UUID, CommercialsException> execute(UUID input) {
            throw new UnsupportedOperationException("not part of the guard's contract");
        }

        ExcursionCommercials load(UUID excursionId, UUID requesterSupplierId) {
            return getOwnedBy(excursionId, requesterSupplierId);
        }

        ExcursionCommercials route(UUID excursionId, UUID requesterSupplierIdOrNull) {
            return getForRequester(excursionId, requesterSupplierIdOrNull);
        }
    }

    private final Probe probe = new Probe();

    @Test
    void theOwningSupplierLoadsItsOwnCommercials() {
        assertThat(probe.load(EXCURSION, OWNER).excursionId()).isEqualTo(EXCURSION);
    }

    @Test
    void aMissingSupplierScopeFailsFastInsteadOfWideningToAdmin() {
        // A12's fix: getOwnedBy no longer treats null as "admin" — forgetting the id is a bug, not a bypass.
        assertThatThrownBy(() -> probe.load(EXCURSION, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("supplier scope required");
    }

    @Test
    void theRequesterRouterIsTheOnePlaceNullStillMeansAdmin() {
        // Dual-portal use cases route through getForRequester, where the wire convention is explicit.
        assertThat(probe.route(EXCURSION, null).excursionId()).isEqualTo(EXCURSION);
        assertThat(probe.route(EXCURSION, OWNER).excursionId()).isEqualTo(EXCURSION);
        assertThatThrownBy(() -> probe.route(EXCURSION, UUID.randomUUID()))
                .isInstanceOf(CommercialsException.CommercialsNotFound.class);
    }

    @Test
    void aForeignSupplierIsToldItDoesNotExistRatherThanThatItIsForbidden() {
        assertThatThrownBy(() -> probe.load(EXCURSION, UUID.randomUUID()))
                .isInstanceOf(CommercialsException.CommercialsNotFound.class);
    }

    @Test
    void anUnknownExcursionIsStillNotFound() {
        assertThatThrownBy(() -> probe.load(UUID.randomUUID(), OWNER))
                .isInstanceOf(CommercialsException.CommercialsNotFound.class);
    }
}
