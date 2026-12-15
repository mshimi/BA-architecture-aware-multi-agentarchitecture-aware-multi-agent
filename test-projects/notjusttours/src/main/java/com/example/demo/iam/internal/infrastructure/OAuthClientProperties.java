package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.SignupSource;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Per-provider OAuth client configuration, bound from {@code iam.oauth.providers.<provider>.*} (e.g.
 * {@code iam.oauth.providers.google.client-id}). Keys are the lower-cased {@link SignupSource} name —
 * {@code google}, {@code apple}, {@code facebook}.
 *
 * <p>Secrets are supplied per environment (env vars / a secrets store), never committed — the repo only
 * carries the non-secret endpoint defaults.
 */
@ConfigurationProperties("iam.oauth")
public record OAuthClientProperties(Map<String, Registration> providers) {

    public OAuthClientProperties {
        providers = providers == null ? Map.of() : Map.copyOf(providers);
    }

    /** The configured registration for a provider, or {@code null} when none is set. */
    public Registration forProvider(SignupSource source) {
        return providers.get(source.name().toLowerCase(Locale.ROOT));
    }

    /**
     * One provider's client registration for the authorization-code flow.
     *
     * <p>All-blank credentials mean "provider disabled" (a sign-in attempt fails with
     * {@code IDENTITY_PROVIDER_ERROR}); a <em>partially</em> configured provider — one of id/redirect set
     * without the other — is a deployment typo and fails at startup instead of at a user's sign-in. The
     * {@code client-secret} is deliberately NOT part of that guard any more: Apple's secret does not exist
     * as configuration (it is minted per exchange from the {@code iam.oauth.apple.*} signing key), so a
     * blank secret is legitimate there — and on Google/Facebook it now fails at the exchange rather than
     * at startup, a recorded trade-off.
     *
     * @param clientId     the OAuth client id
     * @param clientSecret the client secret; blank for Apple when the signing key is configured
     * @param redirectUri  the redirect uri registered with the provider (must match the one the client used)
     * @param tokenUri     the provider's token endpoint (code → tokens)
     * @param userInfoUri  the provider's userinfo endpoint; {@code null} for providers (Apple) whose
     *                     identity is carried in the {@code id_token} instead
     */
    public record Registration(String clientId, String clientSecret, String redirectUri,
                               String tokenUri, String userInfoUri) {

        public Registration {
            boolean anySet = isSet(clientId) || isSet(redirectUri);
            boolean allSet = isSet(clientId) && isSet(redirectUri);
            if (anySet && !allSet) {
                throw new IllegalArgumentException(
                        "iam.oauth.providers.*: client-id and redirect-uri must be set together "
                                + "(all blank disables the provider)");
            }
        }

        private static boolean isSet(String value) {
            return value != null && !value.isBlank();
        }
    }
}
