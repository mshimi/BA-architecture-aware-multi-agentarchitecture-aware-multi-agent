package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.excursion.publication.AutoUnpublishExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises {@code findPublishedIdsBySupplier} and {@link AutoUnpublishExcursionUseCase} — the reconciliation the
 * supplier-deactivation listener drives — end-to-end against a real PostgreSQL (Testcontainers): only the
 * supplier's own published excursions are found, and unpublishing records the reason on the aggregate.
 */
@SpringBootTest
class SupplierUnpublishIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionRepository excursions;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    AutoUnpublishExcursionUseCase autoUnpublish;

    @Test
    @Transactional
    void findsOnlyTheSuppliersPublishedExcursionsAndUnpublishesWithReason() {
        UUID supplierX = UUID.randomUUID();
        UUID supplierY = UUID.randomUUID();

        UUID publishedX = persistPublished("Sunset Cruise X", supplierX);
        UUID draftX = persistDraft("Draft Snorkel X", supplierX);
        UUID publishedY = persistPublished("Reef Dive Y", supplierY);
        em.flush();

        // only supplier X's PUBLISHED excursion is returned — not the draft, not another supplier's
        assertThat(excursions.findPublishedIdsBySupplier(supplierX))
                .contains(publishedX).doesNotContain(draftX, publishedY);

        autoUnpublish.execute(new AutoUnpublishExcursionUseCase.Command(publishedX, "Supplier deactivated"));
        em.flush();

        // it is now unpublished, with the reason recorded, and no longer counts as published
        ExcursionRow row = queries.byId(publishedX).orElseThrow();
        assertThat(row.status()).isEqualTo(ExcursionStatus.UNPUBLISHED);
        assertThat(row.unpublishReason()).isEqualTo("Supplier deactivated");
        assertThat(excursions.findPublishedIdsBySupplier(supplierX)).doesNotContain(publishedX);
    }

    private UUID persistPublished(String title, UUID supplierId) {
        UUID id = UUID.randomUUID();
        Excursion excursion = draft(id, title, supplierId);
        excursion.submitForReview();     // DRAFT → PENDING
        excursion.publish("admin");      // PENDING → PUBLISHED (the readiness gate lives in the use case, not here)
        em.persist(excursion);
        return id;
    }

    private UUID persistDraft(String title, UUID supplierId) {
        UUID id = UUID.randomUUID();
        em.persist(draft(id, title, supplierId));
        return id;
    }

    private Excursion draft(UUID id, String title, UUID supplierId) {
        return Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .id(id)
                .build();
    }
}
