package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Configuration that would half-enable cloud storage must fail at startup.
 *
 * <p>The failure mode being prevented is quiet, not loud: with a bucket name missing, the adapters would still be
 * created and would still answer, but no URL could be minted — so the application would go on streaming every byte
 * of every video through itself, exactly the thing moving to object storage was meant to stop. Nothing would look
 * broken; it would just be slow and expensive, in production, indefinitely.
 */
class MediaStoragePropertiesTest {

    private static final MediaStorageProperties.Local LOCAL = new MediaStorageProperties.Local("/var/media");

    private static MediaStorageProperties.Gcs gcs(String publicBucket, String privateBucket, String baseUrl) {
        return new MediaStorageProperties.Gcs(true, publicBucket, privateBucket, baseUrl,
                Duration.ofMinutes(10), Duration.ofMinutes(15), null, null);
    }

    @Test
    void aFullyConfiguredCloudSetupIsAccepted() {
        assertThatCode(() -> new MediaStorageProperties(LOCAL, gcs("pub", "priv", "https://cdn.example.test")))
                .doesNotThrowAnyException();
    }

    @Test
    void enablingCloudStorageWithoutBucketsIsRejected() {
        assertThatThrownBy(() -> new MediaStorageProperties(LOCAL, gcs(null, "priv", "https://cdn.example.test")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public-bucket");

        assertThatThrownBy(() -> new MediaStorageProperties(LOCAL, gcs("pub", "  ", "https://cdn.example.test")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private-bucket");
    }

    @Test
    void enablingCloudStorageWithoutAPublicBaseUrlIsRejected() {
        assertThatThrownBy(() -> new MediaStorageProperties(LOCAL, gcs("pub", "priv", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public-base-url");
    }

    /**
     * The storage key is appended to this value verbatim, and the frontend appends to its own copy the same way. A
     * trailing slash on one side and not the other yields {@code //public/...}, which some CDNs normalise and some
     * serve as a different, missing object — so it is refused rather than quietly trimmed.
     */
    @Test
    void aTrailingSlashOnThePublicBaseUrlIsRejected() {
        assertThatThrownBy(() -> new MediaStorageProperties(LOCAL, gcs("pub", "priv", "https://cdn.example.test/")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not end with");
    }

    @Test
    void aMissingLocalBasePathIsRejected() {
        assertThatThrownBy(() -> new MediaStorageProperties(new MediaStorageProperties.Local(" "), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("base-path");
    }

    /** With no cloud block bound at all, callers still get one — disabled — rather than a null to guard against. */
    @Test
    void anAbsentCloudBlockBecomesADisabledOne() {
        MediaStorageProperties properties = new MediaStorageProperties(LOCAL, null);

        assertThat(properties.gcs()).isNotNull();
        assertThat(properties.gcs().enabled()).isFalse();
    }

    @Test
    void aNonPositiveUrlLifetimeIsRejected() {
        assertThatThrownBy(() -> new MediaStorageProperties.Gcs(true, "pub", "priv", "https://cdn.example.test",
                Duration.ZERO, Duration.ofMinutes(15), null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("signed-url-ttl");
    }
}
