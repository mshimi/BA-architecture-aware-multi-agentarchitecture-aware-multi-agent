package com.example.demo.media.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Pins the storage-key format.
 *
 * <p>These strings are a <strong>cross-repository contract</strong>: the frontend composes public media URLs as
 * {@code {CDN base}/{this key}} straight from a media id, with no call to this application
 * ({@code src/modules/media/api/cdn.ts}). So a change here silently breaks every image, video and download on the
 * site until the frontend is changed to match — which is why the literals are asserted rather than derived.
 *
 * <p>If one of these fails, you have changed a published URL. Either revert, or change the frontend composer and
 * re-key the existing objects.
 */
class MediaObjectRefTest {

    private static final UUID ID = UUID.fromString("3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33");

    @ParameterizedTest
    @CsvSource({
            "ORIGINAL,  original",
            "THUMBNAIL, thumbnail",
            "MEDIUM,    medium",
            "LARGE,     large",
    })
    void slotLiteralsAreStable(MediaObjectSlot slot, String expected) {
        assertThat(slot.key()).isEqualTo(expected);
    }

    @Test
    void publicKeysAreTheMediaIdPlusTheSlot() {
        assertThat(MediaObjectRef.original(MediaPrivacy.PUBLIC, ID).canonicalKey())
                .isEqualTo("public/3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33/original");
        assertThat(MediaObjectRef.rendition(MediaPrivacy.PUBLIC, ID, ImageVariant.MEDIUM).canonicalKey())
                .isEqualTo("public/3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33/medium");
    }

    @Test
    void privateKeysDifferOnlyInThePrefix() {
        assertThat(MediaObjectRef.original(MediaPrivacy.PRIVATE, ID).canonicalKey())
                .isEqualTo("private/3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33/original");
        assertThat(MediaObjectRef.rendition(MediaPrivacy.PRIVATE, ID, ImageVariant.THUMBNAIL).canonicalKey())
                .isEqualTo("private/3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33/thumbnail");
    }

    /** The prefix is what a storage adapter routes on, so it has to be exactly these two words. */
    @Test
    void prefixIsThePrivacyWord() {
        assertThat(MediaObjectRef.original(MediaPrivacy.PUBLIC, ID).prefix()).isEqualTo("public");
        assertThat(MediaObjectRef.original(MediaPrivacy.PRIVATE, ID).prefix()).isEqualTo("private");
    }

    /**
     * No extension, ever. The frontend composes a URL from a bare id and has no idea what was uploaded, so an
     * extension could not be reconstructed — the object's stored content type carries that instead.
     */
    @Test
    void keysCarryNoFileExtension() {
        for (MediaObjectSlot slot : MediaObjectSlot.values()) {
            assertThat(new MediaObjectRef(MediaPrivacy.PUBLIC, ID, slot).canonicalKey()).doesNotContain(".");
        }
    }

    @ParameterizedTest
    @CsvSource({"THUMBNAIL, THUMBNAIL", "MEDIUM, MEDIUM", "LARGE, LARGE"})
    void everyImageVariantMapsToItsOwnSlot(ImageVariant variant, MediaObjectSlot expected) {
        assertThat(MediaObjectSlot.fromVariant(variant)).isEqualTo(expected);
    }

    @Test
    void aRefWithoutAnIdIsRejected() {
        assertThatThrownBy(() -> MediaObjectRef.original(MediaPrivacy.PUBLIC, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mediaId");
    }
}
