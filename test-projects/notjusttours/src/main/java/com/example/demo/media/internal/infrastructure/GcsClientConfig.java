package com.example.demo.media.internal.infrastructure;

import com.google.auth.Credentials;
import com.google.auth.ServiceAccountSigner;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ImpersonatedCredentials;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * Builds the Google Cloud Storage client, only when cloud storage is switched on.
 *
 * <p>Credentials come from Application Default Credentials unless a service-account key is explicitly configured.
 * ADC is the intended production setting: on Cloud Run the attached service account is used directly, so there is
 * no key file to mount, rotate or leak.
 *
 * <p>The subtlety is <em>signing</em>. Minting a signed URL requires credentials that can sign, i.e. that implement
 * {@link ServiceAccountSigner}. The service-account identity Cloud Run runs as can (it signs through the IAM
 * credentials API, which is why the service account needs {@code roles/iam.serviceAccountTokenCreator} on itself).
 * The <em>user</em> credentials you get from {@code gcloud auth application-default login} cannot — so testing this
 * against a real bucket from a laptop needs {@code media.storage.gcs.signer-service-account} set to a service
 * account you may impersonate. That is checked at startup rather than at the first private download.
 */
@Configuration
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "true")
class GcsClientConfig {

    private static final Logger log = LoggerFactory.getLogger(GcsClientConfig.class);

    /** Scope required to sign as, or on behalf of, another service account. */
    private static final List<String> CLOUD_PLATFORM = List.of("https://www.googleapis.com/auth/cloud-platform");

    @Bean
    Storage gcsStorage(MediaStorageProperties properties, ResourceLoader resourceLoader) {
        MediaStorageProperties.Gcs gcs = properties.gcs();
        GoogleCredentials credentials = credentials(gcs, resourceLoader);

        if (!(credentials instanceof ServiceAccountSigner)) {
            throw new IllegalStateException("""
                    media.storage.gcs is enabled but the resolved Google credentials cannot sign URLs \
                    (%s). Private media is delivered through signed URLs, so this would fail on the first \
                    download. Run as a service account, or set \
                    media.storage.gcs.signer-service-account to one you may impersonate.\
                    """.formatted(credentials.getClass().getSimpleName()));
        }

        log.info("Media object storage: Google Cloud Storage (public={}, private={}, signing as {})",
                gcs.publicBucket(), gcs.privateBucket(), ((ServiceAccountSigner) credentials).getAccount());

        return StorageOptions.newBuilder().setCredentials(credentials).build().getService();
    }

    private static GoogleCredentials credentials(MediaStorageProperties.Gcs gcs, ResourceLoader resourceLoader) {
        GoogleCredentials base = baseCredentials(gcs, resourceLoader);
        String signer = gcs.signerServiceAccount();
        if (signer == null || signer.isBlank()) {
            return base;
        }
        // Act as the named service account. Needed when the ambient identity cannot sign (a developer's own
        // user credentials) or when signing should be attributed to a dedicated account.
        return ImpersonatedCredentials.create(base, signer, null, CLOUD_PLATFORM, 3600);
    }

    private static GoogleCredentials baseCredentials(MediaStorageProperties.Gcs gcs, ResourceLoader resourceLoader) {
        String location = gcs.credentialsLocation();
        try {
            if (location == null || location.isBlank()) {
                return GoogleCredentials.getApplicationDefault().createScoped(CLOUD_PLATFORM);
            }
            Resource key = resourceLoader.getResource(location);
            if (!key.exists()) {
                throw new IllegalStateException(
                        "media.storage.gcs.credentials-location points at a missing resource: " + location);
            }
            try (InputStream in = key.getInputStream()) {
                return GoogleCredentials.fromStream(in).createScoped(CLOUD_PLATFORM);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to load Google credentials", e);
        }
    }

    /**
     * The signer, exposed separately so the URL adapter can sign without caring how the credentials were obtained.
     * It is the same object the {@link Storage} client authenticates with — one identity, not two.
     */
    @Bean
    ServiceAccountSigner gcsUrlSigner(Storage storage) {
        Credentials credentials = storage.getOptions().getCredentials();
        return (ServiceAccountSigner) credentials;
    }
}
