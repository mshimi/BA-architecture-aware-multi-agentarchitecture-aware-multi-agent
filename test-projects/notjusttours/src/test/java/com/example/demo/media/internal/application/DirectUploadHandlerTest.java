package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.DirectUploadUseCase;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.UploadLimits;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The two-step direct upload, and the checks that make accepting bytes nobody looked at safe.
 *
 * <p>Every test here is about the boundary between "a client sent us something" and "this is now media at a real,
 * public address". The interesting cases are the refusals.
 */
@ExtendWith(MockitoExtension.class)
class DirectUploadHandlerTest {

    @Mock
    MediaObjectUrls objectUrls;
    @Mock
    MediaStorage storage;
    @Mock
    MediaStagingStore stagingStore;
    @Mock
    MediaRepository repository;
    @Mock
    StagedUploadRepository stagingRepository;

    private DirectUploadHandler handler;

    private static final UUID MEDIA_ID = UUID.randomUUID();
    private static final byte[] REAL_JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0};

    @BeforeEach
    void setUp() {
        handler = new DirectUploadHandler(objectUrls, storage, stagingStore, repository, stagingRepository,
                new UploadLimits());
    }

    private DirectUploadUseCase.BeginCommand begin(MediaType type, String mime, long size) {
        return DirectUploadUseCase.BeginCommand.builder()
                .entityType("excursion").entityId("e1")
                .type(type).mimeType(mime).sizeBytes(size)
                .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                .build();
    }

    private void targetIsAvailable() {
        lenient().when(stagingStore.keyFor(any())).thenAnswer(i -> "staging/" + i.getArgument(0));
        lenient().when(objectUrls.uploadTarget(any(), any())).thenAnswer(i -> Optional.of(
                new MediaObjectUrls.UploadTarget(URI.create("https://storage.test/" + i.getArgument(0)),
                        "PUT", Map.of("Content-Type", i.getArgument(1)), Instant.now().plusSeconds(900))));
    }

    /**
     * The bytes must never be signed to the address the media will end up at. Between the PUT and the check, they
     * are whatever the client sent — publishing them at their final public URL first would make this a free host
     * for anything, on our own domain.
     */
    @Test
    void beginSignsIntoStagingRatherThanTheFinalMediaKey() {
        targetIsAvailable();

        DirectUploadUseCase.Target target = handler.begin(begin(MediaType.VIDEO, "video/mp4", 50_000_000));

        assertThat(target.uploadUrl().toString()).contains("staging/" + target.mediaId());
        assertThat(target.uploadUrl().toString()).doesNotContain("public/");
        verify(objectUrls).uploadTarget(eq("staging/" + target.mediaId()), eq("video/mp4"));
    }

    @Test
    void beginRecordsWhatWasPromisedSoAnAbandonedUploadIsRecognisable() {
        targetIsAvailable();

        DirectUploadUseCase.Target target = handler.begin(begin(MediaType.VIDEO, "video/mp4", 1_000));

        ArgumentCaptor<StagedUpload> staged = ArgumentCaptor.forClass(StagedUpload.class);
        verify(stagingRepository).save(staged.capture());
        assertThat(staged.getValue().id()).isEqualTo(target.mediaId());
        assertThat(staged.getValue().staged().mimeType()).isEqualTo("video/mp4");
    }

    /** Refused before a byte moves, rather than after 100 MB has been transferred for nothing. */
    @Test
    void beginRefusesAnOverSizedOrDisallowedUploadWithoutMintingAnything() {
        assertThatThrownBy(() -> handler.begin(begin(MediaType.VIDEO, "video/mp4", 500L * 1024 * 1024)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too large");

        assertThatThrownBy(() -> handler.begin(begin(MediaType.IMAGE, "application/zip", 1_000)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a valid IMAGE");

        verify(objectUrls, never()).uploadTarget(any(), any());
        verify(stagingRepository, never()).save(any());
    }

    /** Without object storage there is nowhere to upload to — the client should post the file instead. */
    @Test
    void beginFailsClearlyWhereDirectUploadIsNotConfigured() {
        when(stagingStore.keyFor(any())).thenReturn("staging/x");
        when(objectUrls.uploadTarget(any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.begin(begin(MediaType.VIDEO, "video/mp4", 1_000)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not available");
    }

    private StagedUpload stagedRow(MediaType type, String mime, long promisedSize) {
        return StagedUpload.of(MEDIA_ID, "excursion", "e1", type, MediaPrivacy.PUBLIC, null,
                new StoredFile("staging/" + MEDIA_ID, mime, promisedSize));
    }

    private void uploadArrived(long actualSize, byte[] head) {
        when(storage.stat("staging/" + MEDIA_ID))
                .thenReturn(Optional.of(new MediaStorage.ObjectStat(actualSize, null)));
        lenient().when(stagingStore.open("staging/" + MEDIA_ID))
                .thenAnswer(i -> new ByteArrayInputStream(head));
    }

    @Test
    void completePromotesTheObjectAndCreatesTheMedia() {
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(stagedRow(MediaType.IMAGE, "image/jpeg", 8)));
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.empty());
        uploadArrived(8, REAL_JPEG);
        when(storage.ingestStaged(any(), any(), any(), any()))
                .thenReturn(new StoredFile("public/" + MEDIA_ID + "/original", "image/jpeg", 8));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        UploadMediaUseCase.Result result = handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID));

        assertThat(result.mediaId()).isEqualTo(MEDIA_ID);
        // Promoted to the key derived from the media id — the address a client will compose for itself.
        verify(storage).ingestStaged(eq("staging/" + MEDIA_ID),
                eq(MediaObjectRef.original(MediaPrivacy.PUBLIC, MEDIA_ID)), eq("image/jpeg"), any());
        // And the staged copy does not linger.
        verify(stagingRepository).deleteById(MEDIA_ID);
        verify(stagingStore).delete("staging/" + MEDIA_ID);
    }

    /**
     * The size promised at begin is a claim; what storage holds is the fact. A client that declared 1 KB and sent
     * 500 MB is refused here, and the object is removed rather than left for the lifecycle rule.
     */
    @Test
    void completeRefusesAnObjectLargerThanTheCapAndDeletesIt() {
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(stagedRow(MediaType.IMAGE, "image/jpeg", 10)));
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.empty());
        uploadArrived(500L * 1024 * 1024, REAL_JPEG);

        assertThatThrownBy(() -> handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too large");

        verify(storage, never()).ingestStaged(any(), any(), any(), any());
        verify(repository, never()).save(any());
        verify(stagingStore).delete("staging/" + MEDIA_ID);
    }

    /**
     * The one nothing else can catch: bytes that are not the format they were uploaded as. Nothing decoded them,
     * and the content type on the object is whatever the client's PUT declared.
     */
    @Test
    void completeRefusesBytesThatAreNotTheDeclaredFormatAndDeletesThem() {
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(stagedRow(MediaType.VIDEO, "video/mp4", 4)));
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.empty());
        uploadArrived(4, new byte[] {0x50, 0x4B, 0x03, 0x04}); // a zip, declared as video/mp4

        assertThatThrownBy(() -> handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a valid video/mp4");

        verify(storage, never()).ingestStaged(any(), any(), any(), any());
        verify(repository, never()).save(any());
        verify(stagingStore).delete("staging/" + MEDIA_ID);
    }

    /** Completing something that was never begun, or whose window has passed, is a client error not a 500. */
    @Test
    void completeRejectsAnUnknownUpload() {
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no upload was begun");
    }

    /** Begun, but the client never actually PUT anything. */
    @Test
    void completeRejectsAnUploadThatNeverArrived() {
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(stagedRow(MediaType.IMAGE, "image/jpeg", 8)));
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.empty());
        when(storage.stat("staging/" + MEDIA_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nothing was uploaded");
    }

    /** A retried completion (a dropped response, an impatient client) must not create a second anything. */
    @Test
    void completingTwiceIsHarmless() {
        StagedUpload staged = stagedRow(MediaType.IMAGE, "image/jpeg", 8);
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(staged));
        Media already = Media.of(MEDIA_ID, MediaType.IMAGE,
                new com.example.demo.media.internal.domain.MediaOwner("excursion", "e1"),
                new StoredFile("public/" + MEDIA_ID + "/original", "image/jpeg", 8),
                com.example.demo.media.internal.domain.MediaAccess.publicAccess());
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.of(already));

        UploadMediaUseCase.Result result = handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID));

        assertThat(result.mediaId()).isEqualTo(MEDIA_ID);
        verify(storage, never()).ingestStaged(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    /** A document keeps the name it was uploaded under, so it downloads as itself rather than as a UUID. */
    @Test
    void completeCarriesADocumentsFilenameOntoTheMedia() {
        StagedUpload staged = StagedUpload.of(MEDIA_ID, "support_message", "m1", MediaType.FILE,
                MediaPrivacy.PRIVATE, "user-1",
                new StoredFile("staging/" + MEDIA_ID, "application/pdf", 8), "Rechnung Mai.pdf");
        when(stagingRepository.findById(MEDIA_ID)).thenReturn(Optional.of(staged));
        when(repository.findById(MEDIA_ID)).thenReturn(Optional.empty());
        uploadArrived(8, "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));
        when(storage.ingestStaged(any(), any(), any(), any()))
                .thenReturn(new StoredFile("private/" + MEDIA_ID + "/original", "application/pdf", 8));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        handler.complete(new DirectUploadUseCase.CompleteCommand(MEDIA_ID));

        verify(storage).ingestStaged(any(), eq(MediaObjectRef.original(MediaPrivacy.PRIVATE, MEDIA_ID)),
                eq("application/pdf"), eq("Rechnung Mai.pdf"));
        ArgumentCaptor<Media> saved = ArgumentCaptor.forClass(Media.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().downloadFilename()).isEqualTo("Rechnung Mai.pdf");
    }
}
