package com.example.demo.catalog.internal.application.usecases.excursion.media;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.media.MediaEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Appends a video that has <em>already been uploaded</em> — the second half of a direct upload, where the bytes
 * went straight to object storage rather than through this application.
 *
 * <p>The counterpart to {@link AddVideoUseCase}, which takes the file itself. Both end at the same place; they
 * differ only in how the bytes got there. This one exists because a video is larger than the request body a
 * managed platform will accept, so on such a platform the multipart route is not merely slow, it is unavailable.
 *
 * <p>Authorisation is the same as every other edit here: the caller must own the excursion. Which media id is
 * attached is not itself an authorisation question — exactly as for {@code setExcursionCoverImage}, which has
 * always taken a media id — and an id that was never completed simply resolves to nothing.
 */
@UseCase
public class AttachVideoUseCase extends ExcursionUseCase<AttachVideoUseCase.Command, Void> {

    public AttachVideoUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, UUID mediaId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateMedia(new MediaEdit.AddVideo(command.mediaId()));
            save(excursion);
            return Result.success(null);
        });
    }
}
