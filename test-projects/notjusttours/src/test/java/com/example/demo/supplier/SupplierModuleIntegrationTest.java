package com.example.demo.supplier;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.internal.domain.supplier.CompanyProfile;
import com.example.demo.supplier.internal.domain.supplier.PayoutDetails;
import com.example.demo.supplier.internal.domain.supplier.Supplier;
import com.example.demo.supplier.internal.domain.supplier.SupplierRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code supplier} module against H2: the aggregate round-trips through the
 * repository adapter (including the {@code services} / {@code payouts} {@code @ElementCollection}s), the
 * {@link SupplierEvent.Registered} event is published, and {@link SupplierQueries#isActiveSupplier} returns
 * present-true / present-false / empty for active / inactive / unknown suppliers (F9). Transactional (rolls back).
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class SupplierModuleIntegrationTest {

    @Autowired
    SupplierRepository repository;

    @Autowired
    SupplierQueries queries;

    private static CompanyProfile profile() {
        return new CompanyProfile("Red Sea Diving Co", "book@redsea.example", "owner@redsea.example",
                "+20 100 123 456", "EG", "We run dives and safaris.");
    }

    @Test
    void registersPersistsAndPublishesRegistered(AssertablePublishedEvents events) {
        Supplier supplier = Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin");
        supplier.assignService(ServiceType.EXCURSIONS);
        supplier.assignPayout(new PayoutDetails(
                "Red Sea Diving Co", "DE89370400440532013000", "COBADEFFXXX", "Commerzbank", "DE", Currency.EUR));
        UUID id = repository.save(supplier).id();

        Supplier reloaded = repository.findById(id).orElseThrow();
        assertThat(reloaded.slug()).isEqualTo("red-sea-diving-co");
        assertThat(reloaded.profile().companyName()).isEqualTo("Red Sea Diving Co");
        assertThat(reloaded.profile().country()).isEqualTo("EG");
        assertThat(reloaded.details().isEmpty()).isTrue();
        assertThat(reloaded.services()).containsExactly(ServiceType.EXCURSIONS);
        assertThat(reloaded.payouts()).hasSize(1);
        assertThat(reloaded.payouts().getFirst().ibanMasked()).isEqualTo("DE89****3000");
        assertThat(reloaded.payouts().getFirst().currency()).isEqualTo(Currency.EUR);

        assertThat(events).contains(SupplierEvent.Registered.class)
                .matching(e -> e.supplierId().equals(id));
    }

    @Test
    void updatingTheProfilePublishesProfileUpdated(AssertablePublishedEvents events) {
        // F1: consumers denormalizing the company name (transfers' live snapshots) refresh on this event.
        Supplier supplier = repository.save(Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin"));
        supplier.updateProfile(new CompanyProfile("Blue Sea Diving Co", "book@redsea.example",
                "owner@redsea.example", "+20 100 123 456", "EG", "We run dives and safaris."));
        UUID id = repository.save(supplier).id();

        assertThat(events).contains(SupplierEvent.ProfileUpdated.class)
                .matching(e -> e.supplierId().equals(id));
    }

    @Test
    void isActiveSupplierReflectsStatusAndIsEmptyForUnknown() {
        assertThat(queries.isActiveSupplier(UUID.randomUUID())).isEmpty();

        Supplier active = repository.save(Supplier.register(profile(), SignupFlow.ADMIN_CREATED, "admin"));
        assertThat(queries.isActiveSupplier(active.id())).contains(true);

        active.suspend("Late payouts");
        repository.save(active);
        assertThat(queries.isActiveSupplier(active.id())).contains(false);
    }
}
