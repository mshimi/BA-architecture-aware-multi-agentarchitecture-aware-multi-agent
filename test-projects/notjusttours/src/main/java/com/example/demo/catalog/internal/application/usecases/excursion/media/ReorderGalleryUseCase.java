package com.example.demo.catalog.internal.application.usecases.excursion.media;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.media.MediaEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-sequences the whole gallery in one transaction: the given ids get priorities {@code 0..n-1} in list
 * order. Replaces the drag-and-drop UI's old N-request dance (one PATCH per image), where a mid-sequence
 * failure left the gallery half-reordered — here it's all-or-nothing, and a single optimistic-lock version
 * bump instead of n.
 */
@UseCase
public class ReorderGalleryUseCase extends ExcursionUseCase<ReorderGalleryUseCase.Command, Void> {

    public ReorderGalleryUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, List<UUID> mediaIds) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            List<UUID> order = command.mediaIds();
            for (int i = 0; i < order.size(); i++) {
                excursion.updateMedia(new MediaEdit.ReorderImage(order.get(i), i));
            }
            save(excursion);
            return Result.success(null);
        });
    }
}
