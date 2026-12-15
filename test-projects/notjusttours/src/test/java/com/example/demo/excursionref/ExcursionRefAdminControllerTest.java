package com.example.demo.excursionref;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the excursionref admin APIs (categories, tags, info-items, review-points, booking-fields):
 * admin gating plus a create / fetch / list flow per aggregate, including the type and select filters.
 * Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionRefAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    private UUID createReturningId(String path, String body) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post(path)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    @Test
    void adminEndpointsAreGated() throws Exception {
        mockMvc.perform(get("/api/admin/categories").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void categoryCreateFetchAndSearch() throws Exception {
        UUID id = createReturningId("/api/admin/categories", "{\"name\":{\"ENGLISH\":\"Diving\"},\"sortOrder\":1}");

        // Single fetch defaults to the full Detail.
        mockMvc.perform(get("/api/admin/categories/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name.ENGLISH").value("Diving"))
                .andExpect(jsonPath("$.slug").value("diving"))
                .andExpect(jsonPath("$.sortOrder").value(1));

        // ?view=summary drops the detail-only fields — but keeps the position, which consumers order by.
        mockMvc.perform(get("/api/admin/categories/" + id + "?view=summary").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("diving"))
                .andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.sortOrder").value(1));

        // List defaults to Summary items (no detail-only fields)...
        mockMvc.perform(get("/api/admin/categories?q=div").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].slug").value("diving"))
                .andExpect(jsonPath("$.items[0].active").doesNotExist());

        // ...and ?view=detail switches the page items to the full Detail shape.
        mockMvc.perform(get("/api/admin/categories?q=div&view=detail").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].sortOrder").value(1));
    }

    @Test
    void tagCreateAndFetch() throws Exception {
        UUID id = createReturningId("/api/admin/tags",
                "{\"name\":{\"ENGLISH\":\"Family Friendly\",\"GERMAN\":\"Familienfreundlich\"}}");
        mockMvc.perform(get("/api/admin/tags/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name.ENGLISH").value("Family Friendly"))
                .andExpect(jsonPath("$.name.GERMAN").value("Familienfreundlich"))
                .andExpect(jsonPath("$.slug").value("family-friendly"));
    }

    @Test
    void infoItemCreateAndFilterByType() throws Exception {
        createReturningId("/api/admin/info-items", "{\"text\":{\"ENGLISH\":\"Lunch included\"},\"type\":\"INCLUSION\"}");
        mockMvc.perform(get("/api/admin/info-items?type=INCLUSION").header("Authorization", adminAuth()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/admin/info-items?type=NOTICE").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void reviewPointCreateAndFetch() throws Exception {
        UUID id = createReturningId("/api/admin/review-points", "{\"label\":{\"ENGLISH\":\"Guide\"},\"iconKey\":\"star\"}");
        mockMvc.perform(get("/api/admin/review-points/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iconKey").value("star"))
                .andExpect(jsonPath("$.label.ENGLISH").value("Guide"));
    }

    @Test
    void bookingFieldCreateSelectAndFilter() throws Exception {
        UUID id = createReturningId("/api/admin/booking-fields",
                "{\"label\":{\"ENGLISH\":\"T-shirt size\"},\"type\":\"SELECT\",\"selectOptions\":[\"S\",\"M\",\"L\"]}");
        mockMvc.perform(get("/api/admin/booking-fields/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("SELECT"))
                .andExpect(jsonPath("$.selectOptions").isArray())
                .andExpect(jsonPath("$.code").value("t-shirt-size"));
        mockMvc.perform(get("/api/admin/booking-fields?type=SELECT").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.total").value(1));
    }

    // ── bulk reorder ────────────────────────────────────────────────────────────────────────────────

    private static String idsBody(List<UUID> ids) {
        return "{\"ids\":[" + ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",")) + "]}";
    }

    private static List<UUID> orderOf(MvcResult result) throws Exception {
        List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$[*].id");
        return ids.stream().map(UUID::fromString).toList();
    }

    private List<UUID> orderAt(String path) throws Exception {
        return orderOf(mockMvc.perform(get(path).header("Authorization", adminAuth()))
                .andExpect(status().isOk()).andReturn());
    }

    @Test
    void categoriesCanBeReorderedAsOneWholeListAndAnythingElseIsRefused() throws Exception {
        // created without a position they append in creation order
        UUID a = createReturningId("/api/admin/categories", "{\"name\":{\"ENGLISH\":\"Order A\"}}");
        UUID b = createReturningId("/api/admin/categories", "{\"name\":{\"ENGLISH\":\"Order B\"}}");
        UUID c = createReturningId("/api/admin/categories", "{\"name\":{\"ENGLISH\":\"Order C\"}}");
        List<UUID> all = orderAt("/api/admin/categories/order");
        assertThat(all).containsSubsequence(a, b, c);
        assertThat(all.indexOf(c) - all.indexOf(a)).isEqualTo(2);

        // reverse just those three within the whole list
        List<UUID> reversed = new ArrayList<>(all);
        reversed.set(all.indexOf(a), c);
        reversed.set(all.indexOf(c), a);
        mockMvc.perform(asAdmin(put("/api/admin/categories/order")).contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody(reversed)))
                .andExpect(status().isNoContent());

        MvcResult after = mockMvc.perform(get("/api/admin/categories/order").header("Authorization", adminAuth()))
                .andExpect(status().isOk()).andReturn();
        assertThat(orderOf(after)).isEqualTo(reversed);
        // positions are the list indexes, whatever they were before
        List<Integer> positions = JsonPath.read(after.getResponse().getContentAsString(), "$[*].sortOrder");
        assertThat(positions).isEqualTo(IntStream.range(0, reversed.size()).boxed().toList());
        mockMvc.perform(get("/api/admin/categories/" + c).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.sortOrder").value(all.indexOf(a)));

        // a subset, an unknown id, a duplicate — each is a 422 and changes nothing
        List<UUID> subset = new ArrayList<>(reversed);
        subset.remove(b);
        mockMvc.perform(asAdmin(put("/api/admin/categories/order")).contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody(subset)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"))
                .andExpect(jsonPath("$.message").value(containsString("missing")));
        List<UUID> unknown = new ArrayList<>(reversed);
        unknown.set(0, UUID.randomUUID());
        mockMvc.perform(asAdmin(put("/api/admin/categories/order")).contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody(unknown)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"));
        List<UUID> duplicated = new ArrayList<>(reversed);
        duplicated.add(a);
        mockMvc.perform(asAdmin(put("/api/admin/categories/order")).contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody(duplicated)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"));
        assertThat(orderAt("/api/admin/categories/order")).isEqualTo(reversed);

        // and a customer may not even look
        mockMvc.perform(get("/api/admin/categories/order").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void infoItemsAreReorderedPerTypeAndOtherTypesAreLeftAlone() throws Exception {
        UUID in1 = createReturningId("/api/admin/info-items", "{\"text\":{\"ENGLISH\":\"Lunch\"},\"type\":\"INCLUSION\"}");
        UUID in2 = createReturningId("/api/admin/info-items", "{\"text\":{\"ENGLISH\":\"Guide\"},\"type\":\"INCLUSION\"}");
        UUID notice = createReturningId("/api/admin/info-items", "{\"text\":{\"ENGLISH\":\"Passport\"},\"type\":\"NOTICE\"}");
        List<UUID> inclusions = orderAt("/api/admin/info-items/order?type=INCLUSION");
        assertThat(inclusions).containsSubsequence(in1, in2).doesNotContain(notice);
        int noticePositionBefore = JsonPath.read(mockMvc.perform(get("/api/admin/info-items/" + notice)
                .header("Authorization", adminAuth())).andReturn().getResponse().getContentAsString(), "$.sortOrder");

        List<UUID> swapped = new ArrayList<>(inclusions);
        Collections.swap(swapped, swapped.indexOf(in1), swapped.indexOf(in2));
        mockMvc.perform(asAdmin(put("/api/admin/info-items/order")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INCLUSION\"," + idsBody(swapped).substring(1)))
                .andExpect(status().isNoContent());

        assertThat(orderAt("/api/admin/info-items/order?type=INCLUSION")).isEqualTo(swapped);
        mockMvc.perform(get("/api/admin/info-items/" + notice).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.sortOrder").value(noticePositionBefore));

        // the type is required for the read, and an inclusion listed under NOTICE is not a permutation of NOTICE
        mockMvc.perform(get("/api/admin/info-items/order").header("Authorization", adminAuth()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asAdmin(put("/api/admin/info-items/order")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"NOTICE\"," + idsBody(List.of(in1)).substring(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"));
    }

    @Test
    void reviewPointsCanBeReorderedAndACreateWithoutAPositionAppends() throws Exception {
        UUID first = createReturningId("/api/admin/review-points", "{\"label\":{\"ENGLISH\":\"Order One\"}}");
        UUID second = createReturningId("/api/admin/review-points", "{\"label\":{\"ENGLISH\":\"Order Two\"}}");
        List<UUID> all = orderAt("/api/admin/review-points/order");
        assertThat(all).endsWith(first, second); // appended after whatever existed, in creation order

        List<UUID> moved = new ArrayList<>(all);
        moved.remove(second);
        moved.add(0, second);
        mockMvc.perform(asAdmin(put("/api/admin/review-points/order")).contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody(moved)))
                .andExpect(status().isNoContent());
        assertThat(orderAt("/api/admin/review-points/order")).isEqualTo(moved);
        mockMvc.perform(get("/api/admin/review-points/" + second).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.sortOrder").value(0));
    }
}
