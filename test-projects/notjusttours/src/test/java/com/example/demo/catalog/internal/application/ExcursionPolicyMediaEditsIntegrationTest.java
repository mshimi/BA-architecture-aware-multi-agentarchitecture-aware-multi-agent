package com.example.demo.catalog.internal.application;

import com.example.demo.media.TestImages;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.RemoveCancellationPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.SetCancellationPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.AddChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.RemoveChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.AddImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.RemoveImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.SetCoverImageUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicyBuilder;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the cancellation-policy, children-policy and media edit use cases against real data — the mutation is
 * visible through the read model. These carry no external references, so no validation is involved.
 */
@SpringBootTest
class ExcursionPolicyMediaEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    SetCancellationPolicyUseCase setCancellation;

    @Autowired
    RemoveCancellationPolicyUseCase removeCancellation;

    @Autowired
    AddChildrenPolicyUseCase addChildrenPolicy;

    @Autowired
    RemoveChildrenPolicyUseCase removeChildrenPolicy;

    @Autowired
    AddImageUseCase addImage;

    @Autowired
    SetCoverImageUseCase setCover;

    @Autowired
    RemoveImageUseCase removeImage;

    private UUID seedExcursion() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Policy Media Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("policy-media-test").orElseThrow().id();
    }

    @Test
    @Transactional
    void removesAndSetsCancellationPolicy() {
        UUID id = seedExcursion();
        // the builder applies a default policy; remove clears it
        removeCancellation.execute(new RemoveCancellationPolicyUseCase.Command(id, null));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().cancellation()).isNull();

        // set it back
        setCancellation.execute(new SetCancellationPolicyUseCase.Command(id, null, new CancellationPolicyBuilder().build()));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().cancellation()).isNotNull();
    }

    @Test
    @Transactional
    void addsRejectsConflictingAndRemovesChildrenPolicies() {
        UUID id = seedExcursion();

        Result<Void, ExcursionException> added = addChildrenPolicy.execute(new AddChildrenPolicyUseCase.Command(
                id, null, ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION,
                        List.of(new ChildAgeBand("child", 2, 11, 50, 0)))));
        assertThat(added.isSuccess()).isTrue();
        em.flush();
        assertThat(queries.byId(id).orElseThrow().childrenPolicies()).hasSize(1);

        // a second policy covering the same role conflicts
        Result<Void, ExcursionException> conflict = addChildrenPolicy.execute(new AddChildrenPolicyUseCase.Command(
                id, null, ChildrenPolicy.create("More kids", ChildrenPolicyUsage.EXCURSION,
                        List.of(new ChildAgeBand("child", 0, 5, 100, 0)))));
        assertThat(((Result.Failure<Void, ExcursionException>) conflict).error())
                .isInstanceOf(ExcursionException.ChildrenPolicyUsageConflict.class);

        UUID policyId = queries.byId(id).orElseThrow().childrenPolicies().get(0).id();
        removeChildrenPolicy.execute(new RemoveChildrenPolicyUseCase.Command(id, null, policyId));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().childrenPolicies()).isEmpty();
    }

    @Test
    @Transactional
    void addsAndRemovesAGalleryImage() {
        UUID id = seedExcursion();
        MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", TestImages.PNG);

        addImage.execute(new AddImageUseCase.Command(id, null, file));
        em.flush();
        var imageIds = queries.byId(id).orElseThrow().imageIds();
        assertThat(imageIds).hasSize(1);
        UUID mediaId = imageIds.get(0);

        removeImage.execute(new RemoveImageUseCase.Command(id, null, mediaId));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().imageIds()).isEmpty();
    }

    @Test
    @Transactional
    void addsAnImageAndSetsItAsCover() {
        UUID id = seedExcursion();
        MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", TestImages.PNG);

        addImage.execute(new AddImageUseCase.Command(id, null, file));
        em.flush();
        UUID mediaId = queries.byId(id).orElseThrow().imageIds().get(0);

        setCover.execute(new SetCoverImageUseCase.Command(id, null, mediaId));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().coverImageId()).isEqualTo(mediaId);
    }
}
