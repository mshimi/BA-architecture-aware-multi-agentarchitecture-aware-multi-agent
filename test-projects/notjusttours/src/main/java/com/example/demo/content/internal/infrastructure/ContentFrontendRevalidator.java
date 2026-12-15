package com.example.demo.content.internal.infrastructure;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * POSTs the frontend's revalidation webhooks for this module's two caches — page content
 * ({@code /revalidate/content}) and the FAQ list ({@code /revalidate/faqs}) — the one place the content
 * module talks to the frontend's SSR cache. Fired after-commit by the two change listeners, and
 * synchronously by the admin's manual revalidate endpoints; because that second path runs on a request
 * thread, the client carries explicit connect/read timeouts so a hung frontend can never hold an admin
 * request open. Mirrors the language / currency revalidators.
 *
 * <p>Never throws — the outcome says what happened, the caller decides what that means: the listeners
 * ignore everything but the log line (a missed revalidation only means the cache expires later), the
 * admin endpoints map it to a status the portal can show.
 */
@Component
public class ContentFrontendRevalidator {

    private static final Logger log = LoggerFactory.getLogger(ContentFrontendRevalidator.class);

    /** Which of this module's frontend caches to bust. */
    public enum Target {
        CONTENT("content", "page content"),
        FAQS("faqs", "FAQ list");

        private final String path;
        private final String description;

        Target(String path, String description) {
            this.path = path;
            this.description = description;
        }
    }

    /** What a revalidation attempt came to. */
    public enum Status { REVALIDATED, NOT_CONFIGURED, FAILED }

    /** The attempt's outcome; {@code detail} explains anything other than success (else {@code null}). */
    public record Outcome(Status status, String detail) {
    }

    private final RestClient http;
    private final String frontendUrl;
    private final String secret;

    ContentFrontendRevalidator(@Value("${app.frontend.url:}") String frontendUrl,
                               @Value("${app.frontend.revalidate-secret:}") String secret) {
        this.frontendUrl = frontendUrl;
        this.secret = secret;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** Tell the frontend to drop the target's cache. Logs failures; never throws. */
    public Outcome revalidate(Target target) {
        if (frontendUrl.isBlank() || secret.isBlank()) {
            return new Outcome(Status.NOT_CONFIGURED,
                    "app.frontend.url / app.frontend.revalidate-secret are not configured");
        }
        try {
            http.post()
                    .uri(frontendUrl + "/revalidate/" + target.path)
                    .header("X-Revalidate-Secret", secret)
                    .retrieve()
                    .toBodilessEntity();
            return new Outcome(Status.REVALIDATED, null);
        } catch (RuntimeException ex) {
            log.warn("Failed to revalidate the frontend {} cache at {}: {}",
                    target.description, frontendUrl, ex.getMessage());
            return new Outcome(Status.FAILED,
                    "the frontend webhook at " + frontendUrl + " failed: " + ex.getMessage());
        }
    }
}
