package com.example.demo.shared.web;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The three cache-version headers reach a real response. This is the part a unit test cannot show: that the filter is
 * registered on the API paths, that all three sources are wired in, and that each has a value by the time a request
 * arrives.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ResourceVersionHeaderIntegrationTest {

    private static final String HEX_16 = "[0-9a-f]{16}";

    @Autowired
    MockMvc mvc;

    @Test
    void publicReadsCarryEveryVersionHeader() throws Exception {
        mvc.perform(get("/api/public/languages"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Version", matchesPattern(HEX_16)))
                .andExpect(header().string("X-Language-Version", matchesPattern(HEX_16)))
                .andExpect(header().string("X-Currency-Version", matchesPattern(HEX_16)));
    }

    /**
     * Stamped across the whole API, not just the content endpoints — that is what lets a client notice a change from
     * whatever call it was already making instead of spending a request to ask.
     */
    @Test
    void anyApiResponseCarriesThem() throws Exception {
        mvc.perform(get("/api/public/currencies"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Version", matchesPattern(HEX_16)));
    }

    /**
     * The case the filter ordering exists for. {@code ShallowEtagHeaderFilter} already answers a matching
     * {@code If-None-Match} with {@code 304} and no body, and a repeat visit is exactly when a client most needs to
     * know whether its cached content is current. Because the version headers are written before the chain runs —
     * and outside the ETag filter — they are on the response whichever way it resolves. Written afterwards they
     * would vanish on precisely these requests.
     */
    @Test
    void aNotModifiedResponseStillCarriesThem() throws Exception {
        String etag = mvc.perform(get("/api/public/languages"))
                .andExpect(status().isOk())
                .andExpect(header().exists("ETag"))
                .andReturn()
                .getResponse()
                .getHeader("ETag");

        mvc.perform(get("/api/public/languages").header("If-None-Match", etag))
                .andExpect(status().isNotModified())
                .andExpect(header().string("X-Content-Version", matchesPattern(HEX_16)))
                .andExpect(header().string("X-Language-Version", matchesPattern(HEX_16)))
                .andExpect(header().string("X-Currency-Version", matchesPattern(HEX_16)));
    }

    /**
     * A request Spring Security turns away never reaches this filter — the security chain is registered far ahead of
     * it — so a rejection carries no version. That is the right way round: a caller who is not allowed the data is
     * not told anything about it either, and a client has no business reading state off a 401.
     */
    @Test
    void aRequestRejectedBySecurityCarriesNoVersion() throws Exception {
        mvc.perform(get("/api/admin/pages/home"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("X-Content-Version"));
    }

    /** Scoped to {@code /api/*}: nothing outside the API pays for a header it has no use for. */
    @Test
    void nonApiResponsesDoNotCarryThem() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(header().doesNotExist("X-Content-Version"));
    }
}
