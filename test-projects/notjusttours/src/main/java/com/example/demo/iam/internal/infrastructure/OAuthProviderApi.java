package com.example.demo.iam.internal.infrastructure;

import java.net.URI;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * Declarative HTTP interface (Framework 7 {@code @HttpExchange}) for the two calls an OAuth code exchange
 * makes; the proxy is built in {@link RestClientOAuthIdentityClient} over the timeout-configured
 * {@link org.springframework.web.client.RestClient}, so what a request <em>is</em> lives here and how it is
 * sent (timeouts, retry) stays with the client. The endpoints are method parameters ({@link URI} overrides
 * any base URL) because they differ per provider registration — Google, Facebook and Apple each bring their
 * own token endpoint, and only some have a userinfo endpoint.
 */
interface OAuthProviderApi {

    /** The authorization-code → token exchange: a form-encoded POST to the provider's token endpoint. */
    @PostExchange(contentType = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    Map<String, Object> exchangeCode(URI tokenUri, @RequestBody MultiValueMap<String, String> form);

    /** The verified-identity read (Google/Facebook; Apple has no userinfo endpoint). */
    @GetExchange
    Map<String, Object> userInfo(URI userInfoUri, @RequestHeader(HttpHeaders.AUTHORIZATION) String bearer);
}
