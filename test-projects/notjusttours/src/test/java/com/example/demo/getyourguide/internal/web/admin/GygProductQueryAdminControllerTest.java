package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.queries.GygProductQueries;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.getyourguide.internal.domain.product.ProductState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygProductQueryAdminControllerTest {
    private final GygProductQueries queries = mock(GygProductQueries.class);
    private final GygProductQueryAdminController controller = new GygProductQueryAdminController(queries);
    private MockMvc mvc;

    @BeforeEach void setup() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        when(queries.list(any())).thenAnswer(invocation -> {
            GygProductQueries.Query query = invocation.getArgument(0);
            return new GygProductQueries.Page(List.of(), 0, query.page(), query.size());
        });
    }

    @Test void listsAllEnvironmentsByDefaultAndDoesNotCacheAdminData() throws Exception {
        mvc.perform(get("/api/admin/getyourguide/products").principal(GygProductAdminControllerTest.admin()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20)).andExpect(jsonPath("$.total").value(0));
        verify(queries).list(new GygProductQueries.Query(null, 0, 20));
    }

    @Test void appliesEnvironmentAndPaginationAndRejectsInvalidInputs() throws Exception {
        mvc.perform(get("/api/admin/getyourguide/products").principal(GygProductAdminControllerTest.admin())
                .param("environment", "PRODUCTION").param("page", "2").param("size", "10"))
                .andExpect(status().isOk());
        verify(queries).list(new GygProductQueries.Query(ChannelEnvironment.PRODUCTION, 2, 10));
        clearInvocations(queries);
        for (var query : List.of("?page=-1", "?size=0", "?size=101", "?environment=UNKNOWN"))
            mvc.perform(get("/api/admin/getyourguide/products" + query).principal(GygProductAdminControllerTest.admin()))
                    .andExpect(status().isBadRequest());
        verifyNoInteractions(queries);
    }

    @Test void requiresAnAuthenticatedAdministrator() {
        assertThatThrownBy(() -> controller.list(null, 0, 20, null)).isInstanceOf(AccessDeniedException.class);
        var customer = new JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(),
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        assertThatThrownBy(() -> controller.list(null, 0, 20, customer)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.detail(UUID.randomUUID(), ChannelEnvironment.SANDBOX, null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.detail(UUID.randomUUID(), ChannelEnvironment.SANDBOX, customer)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(queries);
    }

    @Test void detailsRequireAnEnvironmentAndReturnSavedContentWithoutCaching() throws Exception {
        var id = UUID.randomUUID();
        when(queries.find(ChannelEnvironment.SANDBOX, id)).thenReturn(Optional.of(new GygProductQueries.Details(
                id, 3, ChannelEnvironment.SANDBOX, ProductState.DRAFT, ProductContent.empty(), null, null, List.of(),
                new com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReadinessReport(false, List.of()))));
        mvc.perform(get("/api/admin/getyourguide/products/" + id).param("environment", "SANDBOX")
                        .principal(GygProductAdminControllerTest.admin()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.environment").value("SANDBOX")).andExpect(jsonPath("$.options").isEmpty());
        verify(queries).find(ChannelEnvironment.SANDBOX, id);
    }

    @Test void missingOrWrongEnvironmentProductIsNotFoundAndMalformedRequestsAreRejected() throws Exception {
        var id = UUID.randomUUID();
        when(queries.find(ChannelEnvironment.PRODUCTION, id)).thenReturn(Optional.empty());
        mvc.perform(get("/api/admin/getyourguide/products/" + id).param("environment", "PRODUCTION")
                        .principal(GygProductAdminControllerTest.admin())).andExpect(status().isNotFound());
        clearInvocations(queries);
        for (var path : List.of(id.toString(), id + "?environment=UNKNOWN", "not-a-uuid?environment=SANDBOX"))
            mvc.perform(get("/api/admin/getyourguide/products/" + path).principal(GygProductAdminControllerTest.admin()))
                    .andExpect(status().isBadRequest());
        verifyNoInteractions(queries);
    }
}
