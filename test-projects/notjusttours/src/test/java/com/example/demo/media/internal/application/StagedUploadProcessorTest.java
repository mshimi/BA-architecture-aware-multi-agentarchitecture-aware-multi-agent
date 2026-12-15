package com.example.demo.media.internal.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.ByteArrayInputStream;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class StagedUploadProcessorTest {

    @Mock
    StagedUploadRepository stagingRepository;
    @Mock
    MediaStagingStore stagingStore;
    @Mock
    MediaStorage finalStore;
    @Mock
    MediaRepository mediaRepository;
    @Mock
    PlatformTransactionManager transactionManager; // a mock tx manager runs the TransactionTemplate callback inline

    private StagedUploadProcessor processor() {
        return new StagedUploadProcessor(stagingRepository, stagingStore, finalStore, mediaRepository, transactionManager);
    }

    private static StagedUpload staged(UUID mediaId) {
        return StagedUpload.of(mediaId, "excursion", "e1", MediaType.IMAGE, MediaPrivacy.PUBLIC, null,
                new StoredFile("staging-key", "image/jpeg", 100));
    }

    @Test
    void materialisesStagedUploadIntoMediaAndCleansUp() {
        UUID mediaId = UUID.randomUUID();
        when(stagingRepository.findById(mediaId)).thenReturn(Optional.of(staged(mediaId)));
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.empty());
        when(stagingStore.open("staging-key")).thenReturn(new ByteArrayInputStream("img".getBytes()));
        MediaObjectRef expectedRef = MediaObjectRef.original(MediaPrivacy.PUBLIC, mediaId);
        when(finalStore.store(any(), eq("image/jpeg"), eq(expectedRef), any()))
                .thenReturn(new StoredFile(expectedRef.canonicalKey(), "image/jpeg", 100));

        processor().process(mediaId);

        // Staged bytes -> the final key derived from the id the owning aggregate already references. Getting this
        // ref wrong would leave the aggregate pointing at a media whose objects live somewhere else entirely.
        verify(finalStore).store(any(), eq("image/jpeg"), eq(expectedRef), any());
        verify(mediaRepository).save(any(Media.class));                              // media row created
        verify(stagingRepository).deleteById(mediaId);                               // staging row removed
        verify(stagingStore).delete("staging-key");                                  // staged bytes removed
    }

    @Test
    void isIdempotentWhenMediaAlreadyExists() {
        UUID mediaId = UUID.randomUUID();
        when(stagingRepository.findById(mediaId)).thenReturn(Optional.of(staged(mediaId)));
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(Media.of(UUID.randomUUID(), MediaType.IMAGE, 
                new com.example.demo.media.internal.domain.MediaOwner("excursion", "e1"),
                new StoredFile("final-key", "image/jpeg", 100),
                com.example.demo.media.internal.domain.MediaAccess.publicAccess())));

        processor().process(mediaId);

        verify(finalStore, never()).store(any(), any(), any(), any());
        verify(mediaRepository, never()).save(any());
        verify(stagingRepository).deleteById(mediaId);  // cleans up the leftover staging
        verify(stagingStore).delete("staging-key");
    }

    @Test
    void noOpWhenNothingStaged() {
        UUID mediaId = UUID.randomUUID();
        when(stagingRepository.findById(mediaId)).thenReturn(Optional.empty());

        processor().process(mediaId);

        verify(finalStore, never()).store(any(), any(), any(), any());
        verify(mediaRepository, never()).save(any());
        verify(stagingStore, never()).delete(any());
    }
}
