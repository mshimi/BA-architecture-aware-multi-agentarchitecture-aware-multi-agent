package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.UploadMediaUseCase.MediaAccessInput;
import com.example.demo.media.internal.domain.ImageProcessor;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.UploadLimits;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class UploadMediaHandlerTest {

    @Mock
    MediaStorage storage;
    @Mock
    MediaRepository repository;
    @Mock
    MediaStagingStore stagingStore;
    @Mock
    StagedUploadRepository stagingRepository;
    @Mock
    StagedUploadProcessor stagedUploadProcessor;
    @Mock
    ImageProcessor imageProcessor;

    private UploadMediaHandler handler() {
        return new UploadMediaHandler(storage, repository, stagingStore, stagingRepository,
                new SyncTaskExecutor(), stagedUploadProcessor, imageProcessor, new UploadLimits());
    }

    private static UploadMediaUseCase.Command command(MediaType type, MediaAccessInput access,
                                                      String mime, byte[] data) {
        return UploadMediaUseCase.Command.builder()
                .entityType("excursion")
                .entityId("e1")
                .type(type)
                .access(access)
                .file(new MockMultipartFile("file", "upload", mime, data))
                .build();
    }

    /** Stub the processor to render all three sizes, as the real one does. */
    private void renderingSucceeds() {
        when(imageProcessor.renditions(any())).thenAnswer(invocation -> Arrays.stream(ImageVariant.values())
                .map(v -> new ImageProcessor.RenderedImage(v, ("bytes-" + v).getBytes(), "image/jpeg"))
                .toList());
    }

    @Test
    void uploadsImageWritingTheOriginalAndEveryRenditionBeforeSaving() {
        renderingSucceeds();
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("key", "image/jpeg", 10));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UploadMediaUseCase.Result result = handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.publicAccess(), "image/jpeg", "image-bytes".getBytes()));

        assertThat(result.type()).isEqualTo(MediaType.IMAGE);
        assertThat(result.mediaId()).isNotNull();
        // Original + three renditions, all before the row exists. This is the invariant the delivery contract
        // rests on: once a media id is observable, every key derived from it resolves.
        verify(storage, times(4)).store(any(), any(), any(), any());
        verify(repository).save(any());
    }

    /**
     * The invariant the whole key scheme rests on: every object lands under the id the caller is handed back, so a
     * client holding only that id can address any of them. If these diverged, the media row would point at one set
     * of keys while every composed URL pointed at another.
     */
    @Test
    void keysEveryObjectUnderTheMediaIdItReturns() {
        renderingSucceeds();
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("key", "image/jpeg", 10));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UploadMediaUseCase.Result result = handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.publicAccess(), "image/jpeg", "bytes".getBytes()));

        ArgumentCaptor<MediaObjectRef> refs = ArgumentCaptor.forClass(MediaObjectRef.class);
        verify(storage, times(4)).store(any(), any(), refs.capture(), any());
        UUID id = result.mediaId();
        assertThat(refs.getAllValues()).containsExactlyInAnyOrder(
                MediaObjectRef.original(MediaPrivacy.PUBLIC, id),
                MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, ImageVariant.THUMBNAIL),
                MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, ImageVariant.MEDIUM),
                MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, ImageVariant.LARGE));
    }

    /**
     * A source that cannot be decoded — corrupt, or a decompression bomb over the pixel budget — must fail the
     * upload rather than produce a media whose rendition keys 404 forever. And the original that was already
     * written has to be cleaned up, or every rejected upload leaks an object.
     */
    @Test
    void failsTheUploadAndCleansUpWhenRenderingFails() {
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("public/x/original", "image/jpeg", 10));
        when(imageProcessor.renditions(any()))
                .thenThrow(new IllegalArgumentException("media: unsupported or corrupt image source"));

        assertThatThrownBy(() -> handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.publicAccess(), "image/jpeg", "not-an-image".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("corrupt");

        verify(repository, never()).save(any());
        verify(storage).delete("public/x/original");
    }

    /** Video and PDF have no renditions, so the decoder is never invoked and the bytes are never buffered. */
    @Test
    void doesNotRenderForNonImageMedia() {
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("key", "video/mp4", 10));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        handler().execute(command(MediaType.VIDEO, MediaAccessInput.publicAccess(), "video/mp4", "vid".getBytes()));

        verify(imageProcessor, never()).renditions(any());
        verify(storage, times(1)).store(any(), any(), any(), any());
    }

    /** Private media is keyed under the private prefix — which is what routes it away from public storage. */
    @Test
    void storesPrivateMediaUnderThePrivatePrefix() {
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("key", "application/pdf", 8));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        handler().execute(command(MediaType.FILE, MediaAccessInput.privateTo(UUID.randomUUID().toString()),
                "application/pdf", "%PDF-1.4".getBytes()));

        ArgumentCaptor<MediaObjectRef> ref = ArgumentCaptor.forClass(MediaObjectRef.class);
        verify(storage).store(any(), any(), ref.capture(), any());
        assertThat(ref.getValue().privacy()).isEqualTo(MediaPrivacy.PRIVATE);
        assertThat(ref.getValue().canonicalKey()).startsWith("private/");
    }

    @Test
    void uploadsFileStreamingOriginalOnly() {
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("key", "application/pdf", 8));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UploadMediaUseCase.Result result = handler().execute(
                command(MediaType.FILE, MediaAccessInput.publicAccess(), "application/pdf", "%PDF-1.4".getBytes()));

        assertThat(result.type()).isEqualTo(MediaType.FILE);
        verify(storage, times(1)).store(any(), any(), any(), any());
        verify(repository).save(any());
    }

    @Test
    void rejectsFileWhoseContentTypeDoesNotMatchDeclaredType() {
        assertThatThrownBy(() -> handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.publicAccess(), "application/pdf", "%PDF".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a valid IMAGE");

        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsOversizedFileWithoutStoring() {
        byte[] tooBig = new byte[16 * 1024 * 1024]; // > 15 MB image cap

        assertThatThrownBy(() -> handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.publicAccess(), "image/jpeg", tooBig)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too large");

        verify(storage, never()).store(any(), any(), any(), any());
    }

    @Test
    void stageAsyncStagesBytesPersistsRowAndKicksOffProcessing() {
        when(stagingStore.stage(any(), any())).thenReturn(new StoredFile("staging-key", "image/jpeg", 3));
        UUID mediaId = UUID.randomUUID();

        UUID returned = handler().stageAsync(UploadMediaUseCase.StagingCommand.builder()
                .mediaId(mediaId)
                .entityType("excursion")
                .entityId("e1")
                .type(MediaType.IMAGE)
                .access(MediaAccessInput.publicAccess())
                .file(new MockMultipartFile("file", "p.jpg", "image/jpeg", new byte[]{1, 2, 3}))
                .build());

        assertThat(returned).isEqualTo(mediaId);
        verify(stagingStore).stage(any(), any());                    // bytes durably staged, synchronously
        verify(stagingRepository).save(any(StagedUpload.class));     // staging row persisted
        verify(stagedUploadProcessor).process(mediaId);              // background processing kicked off
        verify(storage, never()).store(any(), any(), any(), any());         // final store happens in the background
        verify(repository, never()).save(any());                    // media row created in the background
    }

    /**
     * The reason {@code stageAsync} exists is to be called from inside a caller's transaction (the caller
     * supplies the media id up front so its own aggregate can reference it). The staging row then joins that
     * transaction, so submitting the processor immediately would have it look for a row that is not visible
     * yet, find nothing, and return silently — leaving the caller's aggregate pointing at media that never
     * materialises. Processing must therefore wait for the commit.
     */
    @Test
    void stageAsyncDefersProcessingUntilTheCallersTransactionCommits() {
        when(stagingStore.stage(any(), any())).thenReturn(new StoredFile("staging-key", "image/jpeg", 3));
        UUID mediaId = UUID.randomUUID();
        TransactionSynchronizationManager.initSynchronization(); // simulate an active caller transaction
        try {
            handler().stageAsync(UploadMediaUseCase.StagingCommand.builder()
                    .mediaId(mediaId)
                    .entityType("excursion")
                    .entityId("e1")
                    .type(MediaType.IMAGE)
                    .access(MediaAccessInput.publicAccess())
                    .file(new MockMultipartFile("file", "p.jpg", "image/jpeg", new byte[]{1, 2, 3}))
                    .build());

            verify(stagingRepository).save(any(StagedUpload.class));   // row written into the caller's tx
            verify(stagedUploadProcessor, never()).process(any());     // but nothing dispatched yet

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

            verify(stagedUploadProcessor).process(mediaId);            // dispatched only once it is durable
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void stageAsyncRejectsAnOversizedFileBeforeStaging() {
        byte[] tooBig = new byte[16 * 1024 * 1024];

        assertThatThrownBy(() -> handler().stageAsync(UploadMediaUseCase.StagingCommand.builder()
                .mediaId(UUID.randomUUID())
                .entityType("excursion")
                .entityId("e1")
                .type(MediaType.IMAGE)
                .access(MediaAccessInput.publicAccess())
                .file(new MockMultipartFile("file", "p.jpg", "image/jpeg", tooBig))
                .build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too large");

        verify(stagingStore, never()).stage(any(), any());
        verify(stagingRepository, never()).save(any());
    }

    @Test
    void rejectsPrivateUploadWithoutOwnerBeforeStoring() {
        assertThatThrownBy(() -> handler().execute(
                command(MediaType.IMAGE, MediaAccessInput.privateTo(null), "image/jpeg", "x".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("owner");

        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }
}
