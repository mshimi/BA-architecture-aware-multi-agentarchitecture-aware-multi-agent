package com.example.demo.catalog.internal.application.usecases.excursion.publication;

import com.example.demo.catalog.internal.application.CatalogPublicationProperties;
import com.example.demo.catalog.internal.application.CommercialPublicationValidator;
import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.publication.ReadinessReport;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import java.util.List;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes an excursion ({@code PENDING}/{@code UNPUBLISHED} → {@code PUBLISHED}), recording who published so the
 * storefront projection can go live. Gated on publish-readiness: the excursion must satisfy every
 * {@link ReadinessReport} requirement (content complete, cover + gallery images, a category, a cancellation
 * policy, a transfer area when transfer is offered) — else {@link ExcursionException.NotReadyForPublication} —
 * <em>and</em> every reference it carries (supplier / city / transfer areas / classification) must exist and be
 * active — else {@link ExcursionException.InvalidReference} (via {@link ExcursionReferenceValidator}). The domain
 * then enforces the transition's legality ({@link ExcursionException.InvalidPublication}). Admin-only.
 */
@UseCase
public class PublishExcursionUseCase extends ExcursionUseCase<PublishExcursionUseCase.Command, Void> {

    private final ExcursionQueries excursions;
    private final ExcursionReferenceValidator references;
    private final CommercialPublicationValidator commercials;
    private final CatalogPublicationProperties publication;

    public PublishExcursionUseCase(
            ExcursionRepository repo, ExcursionQueries excursions, ExcursionReferenceValidator references,
            CommercialPublicationValidator commercials, CatalogPublicationProperties publication) {
        super(repo);
        this.excursions = excursions;
        this.references = references;
        this.commercials = commercials;
        this.publication = publication;
    }

    /** @param publishedBy identifier of the admin going live (recorded on the aggregate). */
    public record Command(UUID excursionId, String publishedBy) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            var missing = new java.util.ArrayList<>(
                    excursion.readinessReport(publication.requiredLanguages()).missing());
            missing.addAll(commercials.findMissingCommercials(command.excursionId()));
            if (!missing.isEmpty()) {
                throw new ExcursionException.NotReadyForPublication(missing);
            }
            List<String> invalidReferences = excursions.byId(command.excursionId())
                    .map(references::findInactiveReferences)
                    .orElseGet(List::of);
            if (!invalidReferences.isEmpty()) {
                throw new ExcursionException.InvalidReference(String.join("; ", invalidReferences));
            }
            excursion.publish(command.publishedBy());
            save(excursion);
            return Result.success(null);
        });
    }
}
