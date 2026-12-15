package com.example.demo.catalog.internal.application.usecases.excursion.content;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces the set of locales approved for search indexing (SEO batch 3's readiness flag — content saves stay
 * live; only hreflang / sitemap / indexability follow this). English is implied and dropped if passed; any other
 * locale must be structurally complete in the current content or the whole replace fails with
 * {@link ExcursionException.LocaleNotTranslated}.
 */
@UseCase
public class ApproveExcursionLocalesUseCase extends ExcursionUseCase<ApproveExcursionLocalesUseCase.Command, Void> {

    public ApproveExcursionLocalesUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, Set<Language> locales) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.approveLocales(command.locales());
            save(excursion);
            return Result.success(null);
        });
    }
}
