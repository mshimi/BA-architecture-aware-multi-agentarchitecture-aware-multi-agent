package com.example.demo.getyourguide.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The integration's settings ({@code app.getyourguide.*}).
 *
 * <ul>
 *   <li>{@code base-path} — where GetYourGuide reaches us, <em>before</em> the mandatory {@code /1}:
 *       {@code /gygtest} for the certification configuration on {@code api.notjusttours.com}, empty for the
 *       canonical {@code https://host/1/…}. Must be "" or "/segment" exactly (the controllers mount through
 *       the same placeholder); anything else fails at startup.</li>
 *   <li>{@code supplier-id} / {@code supplier-name} — how we identify ourselves on the products list
 *       ({@code GET /1/suppliers/{supplierId}/products/}): one supplier, NotJustTours.</li>
 *   <li>{@code inbound.username} / {@code inbound.password} — the Basic-auth pair GetYourGuide presents to us
 *       (we chose them in their portal). Both blank = nothing gets in.</li>
 *   <li>{@code outbound.base-url} / {@code outbound.username} / {@code outbound.password} — where and how we
 *       call GetYourGuide: {@code https://supplier-api.getyourguide.com} live, the same host with
 *       {@code /sandbox} appended for the self-tests, and the pair they issued us.</li>
 * </ul>
 */
@ConfigurationProperties("app.getyourguide")
public record GygProperties(String basePath, String supplierId, String supplierName, Inbound inbound, Outbound outbound,
                            Catalog catalog, Push push, Certification certification, Test test,
                            Availability availability) {

    public static final String DEFAULT_OUTBOUND_BASE_URL = "https://supplier-api.getyourguide.com";
    public static final String DEFAULT_CATALOG_BASE_URL = "http://127.0.0.1:8080";

    public GygProperties {
        basePath = normaliseBasePath(basePath);
        supplierId = blank(supplierId) ? "notjusttours" : supplierId.strip();
        supplierName = blank(supplierName) ? "NotJustTours" : supplierName.strip();
        inbound = inbound == null ? new Inbound(null, null) : inbound;
        outbound = outbound == null ? new Outbound(null, null, null) : outbound;
        catalog = catalog == null ? new Catalog(null) : catalog;
        push = push == null ? new Push(null, null) : push;
        certification = certification == null ? new Certification(null) : certification;
        test = test == null ? new Test(null, null, null) : test;
        availability = availability == null ? new Availability(null) : availability;
    }

    /**
     * How a per-individual availability line spells its seats ({@code availability.by-category}): aggregated
     * ({@code vacancies}, the default) or per ticket category ({@code vacanciesByCategory}, every sellable
     * person category reporting the shared pool). The contract forbids sending both on one line — GetYourGuide
     * rejects the payload — so this is a choice, and their portal tests validate whichever mode the test form
     * selects. Per-group products always answer aggregated; the feature does not apply to them.
     */
    public record Availability(Boolean byCategory) {
        public Availability {
            byCategory = byCategory != null && byCategory;
        }
    }

    /**
     * The portal's testing configuration as a SECOND inbound surface next to the production one
     * ({@code test.base-path}, e.g. {@code /gygtest}, plus its own Basic-auth pair): the inbound controllers
     * mount under both roots and the chain accepts either pair, so their self-testing tool and their
     * production traffic work at the same time. Blank base path = no separate test surface (the mappings
     * collapse onto the main one); a pair with either half missing is ignored.
     */
    public record Test(String basePath, String username, String password) {
        public Test {
            basePath = normaliseBasePath(basePath);
            username = blank(username) ? null : username.strip();
            password = blank(password) ? null : password;
        }

        public boolean credentialsConfigured() {
            return username != null && password != null;
        }
    }

    /** The security matcher for the test surface — falls back to the main pattern when no test path is set. */
    public String testInboundPattern() {
        return test.basePath().isEmpty() ? inboundPattern() : test.basePath() + "/1/**";
    }

    /**
     * The hardcoded self-test products for GetYourGuide's portal certification ({@code certification.enabled},
     * default off): when on, two fixed products backed by a synthetic calendar are seeded at startup so the
     * portal's "Test your integration" runs against stable, made-up ids — no live excursion involved, and the
     * test bookings sit in this module's tables under those ids. Off, nothing of it exists.
     */
    public record Certification(Boolean enabled) {
        public Certification {
            enabled = enabled != null && enabled;
        }
    }

    /**
     * The availability-push machinery ({@code push.enabled} — off in tests; {@code push.max-per-ten-minutes} — our
     * own ceiling under GetYourGuide's 1000 requests per 10 minutes).
     */
    public record Push(Boolean enabled, Integer maxPerTenMinutes) {
        public Push {
            enabled = enabled == null || enabled;
            maxPerTenMinutes = maxPerTenMinutes == null || maxPerTenMinutes < 1 ? 900 : Math.min(maxPerTenMinutes, 1000);
        }
    }

    /**
     * Where this service's own public storefront API answers — the availability gateway fetches the rate
     * calendar from it over loopback until the catalog publishes an in-process port ({@code catalog.base-url}).
     */
    public record Catalog(String baseUrl,String serviceKey) {
        public Catalog(String baseUrl){this(baseUrl,null);}
        public Catalog {
            serviceKey=blank(serviceKey)?null:serviceKey;
            baseUrl = blank(baseUrl) ? DEFAULT_CATALOG_BASE_URL : stripTrailingSlash(baseUrl.strip());
        }
    }

    /** The prefix every inbound endpoint lives under — {@code <base-path>/1}. */
    public String inboundRoot() {
        return basePath + "/1";
    }

    /** The security matcher for the inbound surface — {@code <base-path>/1/**}. */
    public String inboundPattern() {
        return inboundRoot() + "/**";
    }

    public record Inbound(String username, String password) {
        public Inbound {
            username = blank(username) ? null : username.strip();
            password = blank(password) ? null : password;
        }

        public boolean configured() {
            return username != null && password != null;
        }
    }

    public record Outbound(String baseUrl, String username, String password) {
        public Outbound {
            baseUrl = blank(baseUrl) ? DEFAULT_OUTBOUND_BASE_URL : stripTrailingSlash(baseUrl.strip());
            username = blank(username) ? null : username.strip();
            password = blank(password) ? null : password;
        }

        public boolean configured() {
            return username != null && password != null;
        }
    }

    /**
     * Strict rather than forgiving: the controllers mount at {@code ${app.getyourguide.base-path}/1} through a
     * placeholder, so the raw property and this record must agree character for character. "" or
     * {@code /segment[/segment…]} — no trailing slash, no whitespace.
     */
    private static String normaliseBasePath(String raw) {
        if (blank(raw)) {
            return "";
        }
        var path = raw.strip();
        if (!path.equals(raw) || !path.startsWith("/") || path.endsWith("/") || path.contains("//")
                || !path.matches("(/[A-Za-z0-9._~-]+)+")) {
            throw new IllegalArgumentException("app.getyourguide.base-path must be empty or like /gygtest "
                    + "(leading slash, no trailing slash), got: '" + raw + "'");
        }
        return path;
    }

    private static String stripTrailingSlash(String value) {
        var result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
