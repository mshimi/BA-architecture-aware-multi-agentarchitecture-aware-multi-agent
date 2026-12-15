package com.example.demo.media.internal.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import com.example.demo.media.MediaEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskExecutor;

@ExtendWith(MockitoExtension.class)
class MediaRenditionTriggerTest {

    @Mock
    TaskExecutor taskExecutor;
    @Mock
    MediaPostProcessor postProcessor;

    @Test
    void handsRenditionGenerationToTheBackgroundOnCreated() {
        UUID id = UUID.randomUUID();
        new MediaRenditionTrigger(taskExecutor, postProcessor)
                .onMediaCreated(new MediaEvent.Created(id.toString(), "excursion", "e1"));

        verify(taskExecutor).execute(any());
    }
}
