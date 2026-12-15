package com.example.demo.support.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.TicketMessage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Attachment validation + ingest, against a fake media module (no real upload). */
class AttachmentIngestTest {

    /** A fake media upload that just mints a media id and echoes the requested type. */
    private final UploadMediaUseCase fakeMedia = new UploadMediaUseCase() {
        @Override
        public Result execute(Command command) {
            return new Result(UUID.randomUUID(), command.type());
        }

        @Override
        public UUID stageAsync(StagingCommand command) {
            return UUID.randomUUID();
        }
    };

    private final AttachmentIngest ingest = new AttachmentIngest(fakeMedia);

    private static MultipartFile png() {
        return new MockMultipartFile("files", "photo.png", "image/png", new byte[]{1, 2, 3});
    }

    private static MultipartFile pdf() {
        return new MockMultipartFile("files", "receipt.pdf", "application/pdf", "%PDF-1.4".getBytes());
    }

    @Test
    void bodyOrAtLeastOneAttachmentIsRequired() {
        ingest.validate("hi", List.of());                 // body only — ok
        ingest.validate("", List.of(png()));              // attachment only — ok
        assertThatThrownBy(() -> ingest.validate("   ", List.of()))
                .isInstanceOf(SupportException.EmptyMessage.class);
    }

    @Test
    void atMostThreeAttachments() {
        assertThatThrownBy(() -> ingest.validate("hi", List.of(png(), png(), png(), png())))
                .isInstanceOf(SupportException.TooManyAttachments.class);
    }

    @Test
    void anOversizeAttachmentIsRejected() {
        MultipartFile huge = new MockMultipartFile("files", "big.png", "image/png",
                new byte[(int) (AttachmentIngest.MAX_BYTES + 1)]);
        assertThatThrownBy(() -> ingest.validate("hi", List.of(huge)))
                .isInstanceOf(SupportException.AttachmentTooLarge.class);
    }

    @Test
    void anUnsupportedMimeIsRejected() {
        MultipartFile txt = new MockMultipartFile("files", "notes.txt", "text/plain", "hello".getBytes());
        assertThatThrownBy(() -> ingest.validate("hi", List.of(txt)))
                .isInstanceOf(SupportException.AttachmentType.class);
    }

    @Test
    void ingestUploadsAndAttachesInOrder() {
        TicketMessage message = TicketMessage.of(UUID.randomUUID(), UUID.randomUUID(), MessageKind.CUSTOMER_MESSAGE,
                "see attached");

        ingest.ingest(message, List.of(png(), pdf()), UUID.randomUUID());

        assertThat(message.attachments()).hasSize(2);
        assertThat(message.attachments().get(0).sortOrder()).isZero();
        assertThat(message.attachments().get(0).filename()).isEqualTo("photo.png");
        assertThat(message.attachments().get(0).isImage()).isTrue();
        assertThat(message.attachments().get(1).sortOrder()).isEqualTo(1);
        assertThat(message.attachments().get(1).mimeType()).isEqualTo("application/pdf");
        assertThat(message.attachments().get(1).isImage()).isFalse();
    }
}
