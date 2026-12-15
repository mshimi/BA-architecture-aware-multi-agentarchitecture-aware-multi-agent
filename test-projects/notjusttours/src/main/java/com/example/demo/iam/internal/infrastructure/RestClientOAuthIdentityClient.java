package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.internal.application.OAuthIdentityClient;
import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.infrastructure.OAuthClientProperties.Registration;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * Live {@link OAuthIdentityClient}: runs the OAuth authorization-code exchange against the configured
 * provider over HTTP ({@link RestClient}), then reads the verified identity.
 *
 * <ul>
 *   <li><b>Google / Facebook</b> — exchange the code for an access token at the token endpoint, then call
 *       the configured userinfo endpoint and read {@code sub}/{@code id}, {@code email}, {@code name}.</li>
 *   <li><b>Apple</b> — has no userinfo endpoint; the identity ({@code sub}, {@code email}) is read from the
 *       {@code id_token} JWT returned by the token endpoint. The token came directly from Apple over TLS,
 *       so its claims are trusted without re-verifying the signature here.</li>
 * </ul>
 *
 * <p>Any failure (missing config, rejected code, transport error, no identity) throws — the
 * {@code AuthenticateUserHandler} maps that to {@code IamException.IdentityProviderError}.
 *
 * <p>Apple's client secret is a short-lived ES256 JWT and is minted per exchange by
 * {@link AppleClientSecretFactory} when the signing trio ({@code iam.oauth.apple.*}) is configured — a
 * pre-generated secret expires within six months and then every Apple sign-in dies. Without the trio the
 * static {@code client-secret} is used as before.
 *
 * <p><strong>Timeouts + retry:</strong> this sits on the login path — an unbounded call to a hung identity
 * provider would hold a Tomcat worker indefinitely, so the client carries connect/read timeouts. A transport
 * blip ({@link ResourceAccessException}: connect refused, read timeout) is retried twice with backoff; a
 * provider <em>rejecting</em> the code (4xx) is not retryable and fails straight through to
 * {@code IDENTITY_PROVIDER_ERROR}. Worst case with retries stays ≈ 20s, bounded by the timeouts.
 *
 * <p>The HTTP calls themselves are declared on {@link OAuthProviderApi} and proxied
 * ({@link HttpServiceProxyFactory}) over that timeout-configured {@link RestClient} — exceptions surface
 * exactly as before, so the retry annotation above keeps working unchanged.
 */
@Component
class RestClientOAuthIdentityClient implements OAuthIdentityClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private final OAuthClientProperties properties;
    private final AppleClientSecretFactory appleSecrets;
    private final OAuthProviderApi api;

    RestClientOAuthIdentityClient(OAuthClientProperties properties, AppleClientSecretFactory appleSecrets) {
        this.properties = properties;
        this.appleSecrets = appleSecrets;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        RestClient http = RestClient.builder().requestFactory(requestFactory).build();
        this.api = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(http))
                .build()
                .createClient(OAuthProviderApi.class);
    }

    @Override
    @Retryable(retryFor = ResourceAccessException.class, maxAttempts = 3,
            backoff = @Backoff(delay = 500, multiplier = 2))
    public OAuthIdentity exchange(SignupSource provider, String authorizationCode) {
        Registration reg = properties.forProvider(provider);
        if (reg == null) {
            throw new IllegalStateException("No OAuth client configured for provider " + provider);
        }

        Map<String, Object> token = exchangeCodeForTokens(provider, reg, authorizationCode);

        if (reg.userInfoUri() != null && !reg.userInfoUri().isBlank()) {
            Map<String, Object> info = fetchUserInfo(reg, asString(token.get("access_token")));
            requireVerifiedEmail(info);
            String subject = info.get("sub") != null ? asString(info.get("sub")) : asString(info.get("id"));
            return new OAuthIdentity(subject, asString(info.get("email")), asString(info.get("name")));
        }

        Map<String, Object> claims = decodeIdTokenClaims(asString(token.get("id_token")));
        requireVerifiedEmail(claims);
        return new OAuthIdentity(asString(claims.get("sub")), asString(claims.get("email")), asString(claims.get("name")));
    }

    /**
     * OAuth signups become ACTIVE outright because "the provider vouches for the email" — this makes that
     * sentence true. Google and Apple SAY whether they verified the address ({@code email_verified},
     * boolean or string); an explicit {@code false} means someone typed an address into a provider account
     * and never proved it, and trusting it would let them claim a mailbox they do not own. A provider that
     * does not send the claim at all (Facebook) keeps today's behaviour.
     */
    private static void requireVerifiedEmail(Map<String, Object> claims) {
        Object verified = claims.get("email_verified");
        if (verified == null) {
            return;
        }
        boolean isVerified = verified instanceof Boolean b ? b : Boolean.parseBoolean(verified.toString());
        if (!isVerified) {
            throw new IllegalStateException("Provider reports the email address as unverified");
        }
    }

    private Map<String, Object> exchangeCodeForTokens(SignupSource provider, Registration reg, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("client_id", reg.clientId());
        form.add("client_secret", clientSecretFor(provider, reg));
        form.add("redirect_uri", reg.redirectUri());

        return api.exchangeCode(URI.create(reg.tokenUri()), form);
    }

    /** Apple's secret is minted fresh (an ES256 JWT); everyone else's is the configured string. */
    private String clientSecretFor(SignupSource provider, Registration reg) {
        if (provider == SignupSource.APPLE && appleSecrets.configured()) {
            return appleSecrets.mint(reg.clientId());
        }
        return reg.clientSecret();
    }

    private Map<String, Object> fetchUserInfo(Registration reg, String accessToken) {
        return api.userInfo(URI.create(reg.userInfoUri()), "Bearer " + accessToken);
    }

    /** Decode (without re-verifying — it came straight from the token endpoint) the id_token payload. */
    private static Map<String, Object> decodeIdTokenClaims(String idToken) {
        if (idToken == null) {
            throw new IllegalStateException("Token response carried no id_token");
        }
        String[] segments = idToken.split("\\.");
        if (segments.length < 2) {
            throw new IllegalStateException("Malformed id_token");
        }
        String payload = new String(Base64.getUrlDecoder().decode(segments[1]), StandardCharsets.UTF_8);
        return JsonParserFactory.getJsonParser().parseMap(payload);
    }

    private static String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
