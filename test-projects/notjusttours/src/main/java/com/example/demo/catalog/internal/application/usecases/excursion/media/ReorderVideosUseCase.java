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
 * Re-sequences all videos in one transaction: the given ids get priorities {@code 0..n-1} in list order —
 * the video twin of {@link ReorderGalleryUseCase}, and all-or-nothing for the same reason.
 */
@UseCase
public class ReorderVideosUseCase extends ExcursionUseCase<ReorderVideosUseCase.Command, Void> {

    public ReorderVideosUseCase(ExcursionRepository repo) {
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
                excursion.updateMedia(new MediaEdit.ReorderVideo(order.get(i), i));
            }
            save(excursion);
            return Result.success(null);
        });
    }
}
