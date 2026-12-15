package com.example.demo.catalog.internal.application.usecases.excursion.publication;

import com.example.demo.catalog.internal.application.CatalogPublicationProperties;
import com.example.demo.catalog.internal.application.CommercialPublicationValidator;
import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.catalog.internal.domain.excursion.publication.ReadinessReport;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes an excursion's publication-readiness checklist ({@link ReadinessReport}) — the structural requirements
 * it must still satisfy <em>and</em> any references (supplier / city / transfer areas / classification) that no
 * longer exist or are inactive. A read: it asks the aggregate for its structural report, then enriches it with the
 * {@link ExcursionReferenceValidator} run over the excursion's current references. Scoped by
 * {@code requesterSupplierId} (the supplier portal sees only its own; admin passes {@code null}), so a foreign
 * excursion is a {@code 404}. This is what the UI calls to render the "what to fix before publishing" list.
 */
@UseCase
public class CheckPublishReadinessUseCase
        extends ExcursionUseCase<CheckPublishReadinessUseCase.Command, ReadinessReport> {

    private final ExcursionQueries excursions;
    private final ExcursionReferenceValidator references;
    private final CommercialPublicationValidator commercials;
    private final CatalogPublicationProperties publication;

    public CheckPublishReadinessUseCase(
            ExcursionRepository repo, ExcursionQueries excursions, ExcursionReferenceValidator references,
            CommercialPublicationValidator commercials, CatalogPublicationProperties publication) {
        super(repo);
        this.excursions = excursions;
        this.references = references;
        this.commercials = commercials;
        this.publication = publication;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId) {
    }

    @Override
    @Transactional(readOnly = true)
    public Result<ReadinessReport, ExcursionException> execute(Command command) {
        return attempt(() -> {
            ReadinessReport structural = getForRequester(command.excursionId(), command.requesterSupplierId())
                    .readinessReport(publication.requiredLanguages());
            // Commercial readiness rides in the same checklist: publishing an unpriced excursion used to
            // "succeed" and then silently never go live.
            List<PublishRequirement> missing = new java.util.ArrayList<>(structural.missing());
            missing.addAll(commercials.findMissingCommercials(command.excursionId()));
            List<String> invalidReferences = excursions.byId(command.excursionId())
                    .map(references::findInactiveReferences)
                    .orElseGet(List::of);
            return Result.success(new ReadinessReport(missing).withInvalidReferences(invalidReferences));
        });
    }
}
