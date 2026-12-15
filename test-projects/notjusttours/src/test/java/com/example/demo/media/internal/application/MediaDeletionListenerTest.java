package com.example.demo.media.internal.application;

import static org.mockito.Mockito.verify;

import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.MediaEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link MediaDeletionListener} — verifies each {@link MediaEvent.DeleteRequested}
 * variant maps to the matching {@link DeleteMediaUseCase.Command}.
 */
@ExtendWith(MockitoExtension.class)
class MediaDeletionListenerTest {

    @Mock
    DeleteMediaUseCase deleteMedia;

    private MediaDeletionListener listener() {
        return new MediaDeletionListener(deleteMedia);
    }

    @Test
    void byIdRequestDeletesById() {
        UUID id = UUID.randomUUID();

        listener().on(new MediaEvent.DeleteRequested.ById(id.toString()));

        verify(deleteMedia).execute(new DeleteMediaUseCase.ById(id));
    }

    @Test
    void byParentRequestDeletesByParent() {
        listener().on(new MediaEvent.DeleteRequested.ByParent("excursion", "e1"));

        verify(deleteMedia).execute(new DeleteMediaUseCase.ByParent("excursion", "e1"));
    }

    @Test
    void byParentIdRequestDeletesByParentId() {
        listener().on(new MediaEvent.DeleteRequested.ByParentId("e1"));

        verify(deleteMedia).execute(new DeleteMediaUseCase.ByParentId("e1"));
    }

    @Test
    void byOwnerRequestDeletesByOwner() {
        listener().on(new MediaEvent.DeleteRequested.ByOwner("user-1"));

        verify(deleteMedia).execute(new DeleteMediaUseCase.ByOwner("user-1"));
    }
}