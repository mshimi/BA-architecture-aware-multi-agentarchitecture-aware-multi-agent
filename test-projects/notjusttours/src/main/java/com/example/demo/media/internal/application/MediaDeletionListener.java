package com.example.demo.media.internal.application;

import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.MediaEvent;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Reacts to {@link MediaEvent.DeleteRequested} events published by other modules (e.g. when an
 * excursion is removed, it requests deletion of its media) by invoking {@link DeleteMediaUseCase}.
 *
 * <p>Uses {@code @ApplicationModuleListener} — runs asynchronously in its own transaction after the
 * requesting module's transaction commits, keeping the modules decoupled.
 */
@Component
class MediaDeletionListener {

    private final DeleteMediaUseCase deleteMedia;

    MediaDeletionListener(DeleteMediaUseCase deleteMedia) {
        this.deleteMedia = deleteMedia;
    }

    @ApplicationModuleListener
    void on(MediaEvent.DeleteRequested request) {
        DeleteMediaUseCase.Command command = switch (request) {
            case MediaEvent.DeleteRequested.ById e -> new DeleteMediaUseCase.ById(UUID.fromString(e.mediaId()));
            case MediaEvent.DeleteRequested.ByParent e -> new DeleteMediaUseCase.ByParent(e.parentType(), e.parentId());
            case MediaEvent.DeleteRequested.ByParentId e -> new DeleteMediaUseCase.ByParentId(e.parentId());
            case MediaEvent.DeleteRequested.ByOwner e -> new DeleteMediaUseCase.ByOwner(e.ownerId());
        };
        deleteMedia.execute(command);
    }
}