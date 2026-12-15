package com.example.demo.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.media.UploadMediaUseCase.MediaAccessInput;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code media} module, bootstrapped standalone against H2. They drive the
 * real {@link UploadMediaUseCase} — storage adapter (local filesystem), image processor
 * (Thumbnailator) and JPA persistence — and assert the aggregate round-trips, including its
 * renditions {@code @ElementCollection}.
 */
@ApplicationModuleTest
@Transactional
class MediaModuleIntegrationTest {

    @Autowired
    UploadMediaUseCase upload;

    @Autowired
    MediaRepository repository;

    @Autowired
    DeleteMediaUseCase delete;

    @Test
    void uploadsImageEndToEndStoringTheOriginalAndPublishingCreated(AssertablePublishedEvents events) throws IOException {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpeg(2000, 1500));

        UploadMediaUseCase.Result result = upload.execute(UploadMediaUseCase.Command.builder()
                .entityType("excursion").entityId("e1")
                .type(MediaType.IMAGE)
                .access(MediaAccessInput.publicAccess())
                .file(file)
                .build());

        assertThat(result.type()).isEqualTo(MediaType.IMAGE);
        Media saved = repository.findById(result.mediaId()).orElseThrow();
        assertThat(saved.original()).isNotNull();
        // Renditions are now generated asynchronously, off the request thread (see MediaPostProcessor), so they
        // are not produced within this transactional test — the rendition logic is covered by
        // MediaPostProcessorTest instead.
        // TODO(review): add an async end-to-end test (non-transactional + await) asserting the 3 renditions
        //  eventually appear, if e2e coverage of the background path is wanted.
        assertThat(events).contains(MediaEvent.Created.class)
                .matching(event -> event.mediaId().equals(result.mediaId().toString()));
    }

    @Test
    void uploadsFileEndToEndWithNoRenditions() {
        MockMultipartFile file =
                new MockMultipartFile("file", "doc.pdf", "application/pdf", "%PDF-1.4 minimal".getBytes());

        UploadMediaUseCase.Result result = upload.execute(UploadMediaUseCase.Command.builder()
                .entityType("excursion").entityId("e1")
                .type(MediaType.FILE)
                .access(MediaAccessInput.publicAccess())
                .file(file)
                .build());

        assertThat(result.type()).isEqualTo(MediaType.FILE);
        Media saved = repository.findById(result.mediaId()).orElseThrow();
        assertThat(saved.renditions()).isEmpty();
    }

    @Test
    void deletesUploadedMediaByParentIdRemovingTheRowAndPublishingDeleted(AssertablePublishedEvents events)
            throws IOException {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpeg(2000, 1500));
        UploadMediaUseCase.Result uploaded = upload.execute(UploadMediaUseCase.Command.builder()
                .entityType("excursion").entityId("del-1")
                .type(MediaType.IMAGE)
                .access(MediaAccessInput.publicAccess())
                .file(file)
                .build());
        assertThat(repository.findById(uploaded.mediaId())).isPresent();

        delete.execute(new DeleteMediaUseCase.ByParentId("del-1"));

        assertThat(repository.findByEntityId("del-1")).isEmpty();
        assertThat(events).contains(MediaEvent.Deleted.class)
                .matching(event -> event.mediaId().equals(uploaded.mediaId().toString()));
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }
}