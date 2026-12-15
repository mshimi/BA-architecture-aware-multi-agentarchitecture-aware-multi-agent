package com.example.demo.catalog.internal.application.usecases.excursion.content;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.Slug;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Edits the excursion title. When {@code updateSlug} is set, the slug is re-derived from the new English title
 * ({@link Slug#from}) and rejected with {@link ExcursionException.SlugAlreadyExists} if another excursion
 * already uses it; otherwise the slug is left unchanged. Returns the resulting (possibly new) slug.
 */
@UseCase
public class EditExcursionTitleUseCase extends ExcursionUseCase<EditExcursionTitleUseCase.Command, String> {

    private final com.example.demo.favorites.FavoriteRemap favoriteRemap;

    public EditExcursionTitleUseCase(ExcursionRepository repo, com.example.demo.favorites.FavoriteRemap favoriteRemap) {
        super(repo);
        this.favoriteRemap = favoriteRemap;
    }

    /**
     * @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no ownership
     *                            check); a mismatch yields {@link ExcursionException.ExcursionNotFound}
     * @param updateSlug          whether the title change should re-derive the URL slug (the user's choice)
     */
    public record Command(UUID excursionId, UUID requesterSupplierId, Translated<String> title, boolean updateSlug) {
    }

    @Override
    @Transactional
    public Result<String, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());

            // Resolve and check the new slug BEFORE mutating anything. The uniqueness check runs a query, which
            // auto-flushes a dirty aggregate — so with the title already applied, a rejected edit used to flush the
            // new title on its way to discovering the rejection. attempt() now rolls that back, but not mutating
            // before the check is the more honest order and keeps the rollback a safety net rather than the plan.
            Slug newSlug = null;
            if (command.updateSlug()) {
                String english = command.title().getExact(Language.ENGLISH)
                        .orElseThrow(ExcursionException.EnglishTitleRequired::new);
                newSlug = Slug.from(english);
                if (existsBySlugForOther(newSlug.value(), command.excursionId())) {
                    // Thrown, not returned: a returned failure would skip attempt()'s rollback.
                    throw new ExcursionException.SlugAlreadyExists(newSlug.value());
                }
            }

            String oldSlug = excursion.slug();
            excursion.updateContent(ContentEdit.ofTitle(command.title()));
            if (newSlug != null) {
                excursion.changeSlug(newSlug);
            }
            save(excursion);
            if (newSlug != null && !newSlug.value().equals(oldSlug)) {
                // Likes are keyed by slug (a loose reference); moving them in the SAME transaction is what
                // keeps a re-derived slug from orphaning every heart on the old one (favorites finding F3).
                favoriteRemap.remapSlug(oldSlug, newSlug.value());
            }
            return Result.success(excursion.slug());
        });
    }
}
