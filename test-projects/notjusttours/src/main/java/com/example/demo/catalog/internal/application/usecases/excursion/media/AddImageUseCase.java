package com.example.demo.catalog.internal.application.usecases.excursion.media;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.media.MediaEdit;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploads an image (owned by the excursion) via the media module and appends it to the gallery at the next
 * priority. Mirrors {@code RegisterExcursionUseCase}'s upload flow: upload → resulting media id → assign.
 */
@UseCase
public class AddImageUseCase extends ExcursionUseCase<AddImageUseCase.Command, Void> {

    private static final String MEDIA_ENTITY_TYPE = "excursion";

    private final UploadMediaUseCase uploadMedia;

    public AddImageUseCase(ExcursionRepository repo, UploadMediaUseCase uploadMedia) {
        super(repo);
        this.uploadMedia = uploadMedia;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, MultipartFile file) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            UUID mediaId = uploadMedia.execute(UploadMediaUseCase.Command.builder()
                    .entityType(MEDIA_ENTITY_TYPE)
                    .entityId(command.excursionId().toString())
                    .type(MediaType.IMAGE)
                    .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                    .file(command.file())
                    .build()).mediaId();
            excursion.updateMedia(new MediaEdit.AddImage(mediaId));
            save(excursion);
            return Result.success(null);
        });
    }
}
