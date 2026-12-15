package com.example.demo.media.internal.application;

import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin action: replace a video's cover with a supplied image — the manual counterpart to the automatic
 * {@link VideoPosterProcessor}. Used when the auto-generated frame isn't wanted, or the format couldn't be
 * decoded (e.g. WebM) and there is no auto-cover at all.
 *
 * <p>Uploads the image as a poster owned by the video (so it inherits the video's privacy, gets its renditions,
 * and is cascade-deleted with it), links it onto the video, and deletes the previously-linked poster so covers
 * don't accumulate.
 */
@UseCase
public class SetVideoCoverUseCase {

    private final MediaRepository repository;
    private final UploadMediaUseCase uploadMedia;
    private final DeleteMediaUseCase deleteMedia;

    SetVideoCoverUseCase(MediaRepository repository, UploadMediaUseCase uploadMedia, DeleteMediaUseCase deleteMedia) {
        this.repository = repository;
        this.uploadMedia = uploadMedia;
        this.deleteMedia = deleteMedia;
    }

    /**
     * @throws MediaContentResolver.NotFound if no media has that id
     * @throws IllegalArgumentException      if the media exists but is not a video
     */
    @Transactional
    public Result execute(Command command) {
        Media video = repository.findById(command.videoId())
                .orElseThrow(() -> new MediaContentResolver.NotFound(command.videoId()));
        if (video.type() != MediaType.VIDEO) {
            throw new IllegalArgumentException("media " + command.videoId() + " is not a video");
        }
        UUID previousPoster = video.posterImageId();

        UUID coverId = uploadMedia.execute(UploadMediaUseCase.Command.builder()
                .entityType(Media.POSTER_OWNER_TYPE)
                .entityId(command.videoId().toString())
                .type(MediaType.IMAGE)
                .access(accessInputFor(video))
                .file(command.file())
                .build()).mediaId();

        video.attachPoster(coverId);
        repository.save(video);

        if (previousPoster != null && !previousPoster.equals(coverId)) {
            deleteMedia.execute(new DeleteMediaUseCase.ById(previousPoster));
        }
        return new Result(coverId);
    }

    /** The video whose cover to set, and the replacement image. */
    public record Command(UUID videoId, MultipartFile file) {
    }

    /** The id of the newly-linked cover image (served at {@code /api/media/videos/{videoId}/cover}). */
    public record Result(UUID coverImageId) {
    }

    /** Mirror the video's own visibility onto its cover, so the cover is gated exactly like the video. */
    private static UploadMediaUseCase.MediaAccessInput accessInputFor(Media video) {
        MediaAccess access = video.access();
        return access.privacy() == MediaPrivacy.PUBLIC
                ? UploadMediaUseCase.MediaAccessInput.publicAccess()
                : UploadMediaUseCase.MediaAccessInput.privateTo(access.owner());
    }
}
