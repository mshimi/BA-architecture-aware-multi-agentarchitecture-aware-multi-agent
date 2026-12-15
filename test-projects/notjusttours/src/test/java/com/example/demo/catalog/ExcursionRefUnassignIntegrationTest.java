package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase.Command;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase.RefKind;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment.Scope;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the jsonb "find excursions referencing X" queries and {@link UnassignExcursionRefUseCase} end-to-end
 * against a real PostgreSQL (Testcontainers) — the reconciliation the deactivation listener drives. All five
 * reference kinds are assigned, located by id, then unassigned and confirmed gone.
 */
@SpringBootTest
class ExcursionRefUnassignIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionRepository excursions;

    @Autowired
    UnassignExcursionRefUseCase unassign;

    @Test
    @Transactional
    void findsAndUnassignsEveryReferenceKind() {
        UUID id = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID tagId = UUID.randomUUID();
        UUID infoItemId = UUID.randomUUID();
        UUID reviewPointId = UUID.randomUUID();
        UUID bookingFieldId = UUID.randomUUID();

        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Reef Snorkeling")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .id(id)
                .categories(Set.of(categoryId))
                .tags(Set.of(tagId))
                .infoItems(Set.of(infoItemId))
                .reviewPoints(Set.of(reviewPointId))
                .bookingFields(List.of(new BookingFieldAssignment(bookingFieldId, true, Scope.PER_BOOKING, 0)))
                .build();
        em.persist(excursion);
        em.flush();

        // every kind locates the excursion by the assigned reference id (the jsonb finders)
        assertThat(excursions.findIdsWithCategory(categoryId)).contains(id);
        assertThat(excursions.findIdsWithTag(tagId)).contains(id);
        assertThat(excursions.findIdsWithInfoItem(infoItemId)).contains(id);
        assertThat(excursions.findIdsWithReviewPoint(reviewPointId)).contains(id);
        assertThat(excursions.findIdsWithBookingField(bookingFieldId)).contains(id);

        unassign.execute(new Command(id, RefKind.CATEGORY, categoryId));
        unassign.execute(new Command(id, RefKind.TAG, tagId));
        unassign.execute(new Command(id, RefKind.INFO_ITEM, infoItemId));
        unassign.execute(new Command(id, RefKind.REVIEW_POINT, reviewPointId));
        unassign.execute(new Command(id, RefKind.BOOKING_FIELD, bookingFieldId));
        em.flush();
        em.clear();

        // each reference is now gone, so nothing resolves back to the excursion
        assertThat(excursions.findIdsWithCategory(categoryId)).doesNotContain(id);
        assertThat(excursions.findIdsWithTag(tagId)).doesNotContain(id);
        assertThat(excursions.findIdsWithInfoItem(infoItemId)).doesNotContain(id);
        assertThat(excursions.findIdsWithReviewPoint(reviewPointId)).doesNotContain(id);
        assertThat(excursions.findIdsWithBookingField(bookingFieldId)).doesNotContain(id);
    }
}
