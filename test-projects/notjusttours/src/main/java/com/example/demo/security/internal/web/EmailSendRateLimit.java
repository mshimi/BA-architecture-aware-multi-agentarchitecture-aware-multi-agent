package com.example.demo.security.internal.web;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * Per-ADDRESS throttle on the endpoints that send mail to whatever address they are handed
 * (forgot-password, resend-verification). The IP-keyed {@code AuthRateLimitFilter} bounds one client's
 * request rate, but {@code X-Forwarded-For} is client-controlled — an attacker rotating that header could
 * still pump unlimited mail at one victim's inbox through us. This closes the other axis: at most
 * {@link #MAX_SENDS} mails per address per {@link #WINDOW}, whoever asks.
 *
 * <p>Over the cap the caller still answers 204 and simply does not send — the same anti-enumeration
 * blindness both endpoints already have; a 429 keyed by address would leak that the address is worth
 * throttling. In-memory on purpose (like the login lockout and the IP filter): a restart forgiving the
 * count costs a few extra mails, not a security property.
 */
@Component
class EmailSendRateLimit {

    private static final int MAX_SENDS = 5;
    private static final Duration WINDOW = Duration.ofHours(1);

    private final Cache<String, AtomicInteger> sends = Caffeine.newBuilder()
            // an entry lives exactly one window from its FIRST send — increments mutate in place and do
            // not refresh it, so the counter resets by expiry rather than sliding forever
            .expireAfterWrite(WINDOW)
            .maximumSize(100_000)
            .build();

    /** Count one send attempt for {@code address}; false = over the cap, answer 204 and send nothing. */
    boolean tryAcquire(String address) {
        String key = address.trim().toLowerCase(Locale.ROOT);
        return sends.get(key, ignored -> new AtomicInteger()).incrementAndGet() <= MAX_SENDS;
    }
}
