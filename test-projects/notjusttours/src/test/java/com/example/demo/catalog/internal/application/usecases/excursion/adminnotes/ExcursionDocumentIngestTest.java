package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Document validation + ingest against a fake media module (the AttachmentIngestTest shape). */
class ExcursionDocumentIngestTest {

    private final AtomicReference<UploadMediaUseCase.Command> uploaded = new AtomicReference<>();

    private final UploadMediaUseCase fakeMedia = new UploadMediaUseCase() {
        @Override
        public Result execute(Command command) {
            uploaded.set(command);
            return new Result(UUID.randomUUID(), command.type());
        }

        @Override
        public UUID stageAsync(StagingCommand command) {
            return UUID.randomUUID();
        }
    };

    private final ExcursionDocumentIngest ingest = new ExcursionDocumentIngest(fakeMedia);
    private final com.example.demo.security.UserRole.AdminRole admin =
            new com.example.demo.security.UserRole.AdminRole(UUID.randomUUID(), "Ops Admin", "ops@x.test", Set.of());

    private static MultipartFile file(String name, String mime, byte[] content) {
        return new MockMultipartFile("file", name, mime, content);
    }

    @Test
    void acceptsTheOfficeFamilyAndRefusesEverythingElse() {
        ingest.validate(file("prices.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1}));
        ingest.validate(file("desc.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[]{1}));
        ingest.validate(file("old.xls", "application/vnd.ms-excel", new byte[]{1}));
        ingest.validate(file("old.doc", "application/msword", new byte[]{1}));
        ingest.validate(file("scan.pdf", "application/pdf", new byte[]{1}));
        ingest.validate(file("photo.jpg", "image/jpeg", new byte[]{1}));

        // octet-stream is what browsers sometimes attach to legacy Office files — deliberately refused
        assertThatThrownBy(() -> ingest.validate(file("x.xls", "application/octet-stream", new byte[]{1})))
                .isInstanceOf(ExcursionException.AdminDocumentRejected.class);
        assertThatThrownBy(() -> ingest.validate(file("x.zip", "application/zip", new byte[]{1})))
                .isInstanceOf(ExcursionException.AdminDocumentRejected.class);
    }

    @Test
    void refusesEmptyAndOversizeFilesPerKind() {
        assertThatThrownBy(() -> ingest.validate(file("empty.pdf", "application/pdf", new byte[0])))
                .isInstanceOf(ExcursionException.AdminDocumentRejected.class);
        assertThatThrownBy(() -> ingest.validate(null))
                .isInstanceOf(ExcursionException.AdminDocumentRejected.class);

        // a document may use the 20 MB cap; an image is held to the tighter 15 MB decode budget
        MultipartFile bigDoc = sized("big.pdf", "application/pdf", ExcursionDocumentIngest.MAX_DOCUMENT_BYTES);
        ingest.validate(bigDoc);
        MultipartFile tooBigImage = sized("big.jpg", "image/jpeg", ExcursionDocumentIngest.MAX_IMAGE_BYTES + 1);
        assertThatThrownBy(() -> ingest.validate(tooBigImage))
                .isInstanceOf(ExcursionException.AdminDocumentRejected.class);
    }

    @Test
    void ingestRoutesKindPrivacyAndDenormalizedFields() {
        UUID excursionId = UUID.randomUUID();
        ExcursionAdminDocument document = ingest.ingest(excursionId,
                file("Official Prices 2027.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1, 2}),
                admin);

        assertThat(uploaded.get().type()).isEqualTo(MediaType.FILE);
        assertThat(uploaded.get().entityType()).isEqualTo("excursion_admin_document");
        assertThat(uploaded.get().entityId()).isEqualTo(excursionId.toString());
        assertThat(uploaded.get().access().owner()).isEqualTo(admin.id().toString());
        assertThat(document.filename()).isEqualTo("Official Prices 2027.xlsx");
        assertThat(document.sizeBytes()).isEqualTo(2);
        assertThat(document.uploaderName()).isEqualTo("Ops Admin");
        assertThat(document.isImage()).isFalse();

        ExcursionAdminDocument image = ingest.ingest(excursionId, file("m.png", "image/png", new byte[]{1}), admin);
        assertThat(uploaded.get().type()).isEqualTo(MediaType.IMAGE);
        assertThat(image.isImage()).isTrue();
    }

    private static MultipartFile sized(String name, String mime, long size) {
        return new MockMultipartFile("file", name, mime, new byte[0]) {
            @Override
            public long getSize() {
                return size;
            }

            @Override
            public boolean isEmpty() {
                return false;
            }
        };
    }
}
