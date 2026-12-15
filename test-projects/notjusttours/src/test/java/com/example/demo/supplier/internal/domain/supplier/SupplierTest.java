package com.example.demo.supplier.internal.domain.supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SignupFlow;
import com.example.demo.supplier.SupplierException;
import com.example.demo.supplier.SupplierStatus;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@link Supplier} aggregate and its value objects — mirrors the Go
 * {@code supplier_test.go}: signup-flow starting state, the validation/service invariants, idempotent
 * service assignment, one-payout-per-currency, the suspension-note rule, and value-object validation.
 */
class SupplierTest {

    private static CompanyProfile profile() {
        return new CompanyProfile("Red Sea Diving Co", "book@redsea.example", null, null, null, "We run dives.");
    }

    private static PayoutDetails payout(String holder, Currency currency) {
        return new PayoutDetails(holder, "DE89370400440532013000", "COBADEFFXXX", "Commerzbank", "DE", currency);
    }

    @Test
    void selfRegistrationStartsDraftWithDerivedSlug() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.SELF_REGISTRATION, "tester");

        assertThat(supplier.status()).isEqualTo(SupplierStatus.DRAFT);
        assertThat(supplier.isValidated()).isFalse();
        assertThat(supplier.slug()).isEqualTo("red-sea-diving-co");
        assertThat(supplier.signupFlow()).isEqualTo(SignupFlow.SELF_REGISTRATION);
    }

    @Test
    void adminCreatedStartsActive() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");

        assertThat(supplier.status()).isEqualTo(SupplierStatus.ACTIVE);
        assertThat(supplier.isActive()).isTrue();
    }

    @Test
    void validateRequiresAtLeastOneService() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");

        assertThatExceptionOfType(SupplierException.ServiceRequiredForValidation.class)
                .isThrownBy(() -> supplier.validate("admin"));

        supplier.assignService(ServiceType.EXCURSIONS);
        supplier.validate("admin");
        assertThat(supplier.isValidated()).isTrue();
        assertThat(supplier.validatedBy()).isEqualTo("admin");
        assertThat(supplier.validatedAt()).isNotNull();
    }

    @Test
    void revalidatingIsANoOpAndKeepsTheOriginalAuditTrail() {
        // F8: validate/invalidate no-op when the state already matches, like every other lifecycle transition.
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.assignService(ServiceType.EXCURSIONS);
        supplier.validate("first-admin");
        var originalAt = supplier.validatedAt();

        supplier.validate("second-admin");

        assertThat(supplier.validatedBy()).isEqualTo("first-admin");
        assertThat(supplier.validatedAt()).isEqualTo(originalAt);
    }

    @Test
    void invalidatingANeverValidatedSupplierIsANoOp() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.invalidate();
        assertThat(supplier.isValidated()).isFalse();
    }

    @Test
    void validatedSupplierMayNotDropItsLastService() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.assignService(ServiceType.EXCURSIONS);
        supplier.validate("admin");

        assertThatExceptionOfType(SupplierException.LastServiceCannotBeRemoved.class)
                .isThrownBy(() -> supplier.removeService(ServiceType.EXCURSIONS));

        supplier.assignService(ServiceType.TRANSFERS);
        supplier.removeService(ServiceType.EXCURSIONS); // dropping one of two is fine
        assertThat(supplier.services()).containsExactly(ServiceType.TRANSFERS);
    }

    @Test
    void serviceAssignmentIsIdempotent() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.assignService(ServiceType.EXCURSIONS);
        supplier.assignService(ServiceType.EXCURSIONS);

        assertThat(supplier.services()).containsExactly(ServiceType.EXCURSIONS);
    }

    @Test
    void payoutBookHoldsOneAccountPerCurrencyReplacingOnReassign() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");

        supplier.assignPayout(payout("First Holder", Currency.USD));
        supplier.assignPayout(payout("Second Holder", Currency.USD)); // replaces the USD entry
        assertThat(supplier.payouts()).hasSize(1);
        assertThat(supplier.payouts().getFirst().accountHolderName()).isEqualTo("Second Holder");

        supplier.assignPayout(payout("Euro Holder", Currency.EUR));
        assertThat(supplier.payouts()).hasSize(2);

        supplier.removePayout(Currency.USD);
        assertThat(supplier.payouts()).extracting(PayoutDetails::currency).containsExactly(Currency.EUR);
    }

    @Test
    void suspendRequiresANoteAndReactivateClearsIt() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");

        assertThatExceptionOfType(SupplierException.SuspensionNoteRequired.class)
                .isThrownBy(() -> supplier.suspend("  "));

        supplier.suspend("Late payouts");
        assertThat(supplier.status()).isEqualTo(SupplierStatus.SUSPENDED);
        assertThat(supplier.suspensionNote()).isEqualTo("Late payouts");

        supplier.activate();
        assertThat(supplier.status()).isEqualTo(SupplierStatus.ACTIVE);
        assertThat(supplier.suspensionNote()).isNull();
    }

    @Test
    void deactivateMovesToDeactivated() {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.deactivate();
        assertThat(supplier.status()).isEqualTo(SupplierStatus.DEACTIVATED);
        assertThat(supplier.isActive()).isFalse();
    }

    @Test
    void valueObjectsValidateAndNormalise() {
        // Country upper-cased, IBAN normalised (spaces stripped, upper-cased).
        CompanyProfile p = new CompanyProfile("Acme", "a@b.co", null, "+20 100 000 000", "eg", "Desc");
        assertThat(p.country()).isEqualTo("EG");

        PayoutDetails pd = new PayoutDetails("Holder", "de89 3704 0044 0532 0130 00", "BIC", null, "de", Currency.USD);
        assertThat(pd.iban()).isEqualTo("DE89370400440532013000");
        assertThat(pd.ibanMasked()).isEqualTo("DE89****3000");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CompanyProfile("Acme", "not-an-email", null, null, null, "Desc"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CompanyProfile("Acme", "a@b.co", null, "abc", null, "Desc"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PayoutDetails("Holder", "12345", "BIC", null, "DE", Currency.USD));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CompanyProfile(" ", "a@b.co", null, null, null, "Desc"));
    }
}
