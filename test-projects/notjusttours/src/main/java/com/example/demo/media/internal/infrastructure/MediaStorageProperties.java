package com.example.demo.media.internal.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Where media bytes live, bound from {@code media.storage.*}. One property — {@code media.storage.gcs.enabled} —
 * selects the adapter set; every {@code MediaStorage}, {@code MediaObjectUrls} and {@code MediaStagingStore} pair
 * hangs off it, so no configuration can mix cloud storage with local URL minting.
 *
 * <p>Secrets are never committed: the cloud values are declared in {@code application.properties} as blank
 * {@code ${ENV_VAR:}} placeholders and supplied per environment.
 */
@ConfigurationProperties("media.storage")
public record MediaStorageProperties(
        @DefaultValue Local local,
        @DefaultValue Gcs gcs) {

    public MediaStorageProperties {
        if (local == null || local.basePath() == null || local.basePath().isBlank()) {
            throw new IllegalArgumentException("media.storage.local.base-path must be set");
        }
        gcs = gcs == null ? Gcs.disabled() : gcs; // so no caller has to null-check the cloud block
        // Fail at startup rather than degrading at runtime: a half-configured cloud adapter would otherwise mint
        // no URLs and silently fall back to streaming every byte through the application.
        if (gcs.enabled()) {
            requireSet(gcs.publicBucket(), "media.storage.gcs.public-bucket");
            requireSet(gcs.privateBucket(), "media.storage.gcs.private-bucket");
            requireSet(gcs.publicBaseUrl(), "media.storage.gcs.public-base-url");
            if (gcs.publicBaseUrl().endsWith("/")) {
                throw new IllegalArgumentException(
                        "media.storage.gcs.public-base-url must not end with '/' — the storage key is appended to it");
            }
        }
    }

    private static void requireSet(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(property + " must be set when media.storage.gcs.enabled is true");
        }
    }

    /**
     * The local filesystem adapter's volume. Also hosts the staging store's pending uploads under
     * {@code staging/}, which the orphan sweep deliberately excludes from its key space.
     */
    public record Local(String basePath) {
    }

    /**
     * Google Cloud Storage. Two buckets rather than two prefixes so "can this leak?" is answered by bucket IAM:
     * the public one grants {@code allUsers} object read and sits behind the CDN, the private one grants nothing
     * publicly and is reached only through signed URLs.
     *
     * @param enabled               swaps every storage adapter over to GCS
     * @param publicBucket          bucket for {@code public/**} keys — publicly readable, CDN-fronted
     * @param privateBucket         bucket for {@code private/**} keys — signed access only, never CDN-cached
     * @param publicBaseUrl         CDN origin serving {@code publicBucket} at its <em>root</em>, no trailing slash.
     *                              The full storage key is appended, so this must be the same value the frontend
     *                              composes with.
     * @param signedUrlTtl          how long a private read URL stays valid
     * @param uploadUrlTtl          how long a direct-upload target stays valid
     * @param credentialsLocation   service-account JSON, or blank to use Application Default Credentials. Blank is
     *                              the intended production setting: on Cloud Run the attached service account signs
     *                              via the IAM credentials API, so no key material exists to leak.
     * @param signerServiceAccount  service account to impersonate for signing; blank means sign as whoever ADC
     *                              resolves to
     */
    public record Gcs(
            @DefaultValue("false") boolean enabled,
            String publicBucket,
            String privateBucket,
            String publicBaseUrl,
            @DefaultValue("10m") Duration signedUrlTtl,
            @DefaultValue("15m") Duration uploadUrlTtl,
            String credentialsLocation,
            String signerServiceAccount) {

        /** Cloud storage off — the local adapters are in play. */
        static Gcs disabled() {
            return new Gcs(false, null, null, null, Duration.ofMinutes(10), Duration.ofMinutes(15), null, null);
        }

        public Gcs {
            if (signedUrlTtl == null || signedUrlTtl.isZero() || signedUrlTtl.isNegative()) {
                throw new IllegalArgumentException("media.storage.gcs.signed-url-ttl must be a positive duration");
            }
            if (uploadUrlTtl == null || uploadUrlTtl.isZero() || uploadUrlTtl.isNegative()) {
                throw new IllegalArgumentException("media.storage.gcs.upload-url-ttl must be a positive duration");
            }
        }
    }
}
