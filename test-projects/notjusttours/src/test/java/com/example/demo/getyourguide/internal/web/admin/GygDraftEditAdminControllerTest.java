package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygDraftEditAdminControllerTest {
    final UUID productId = UUID.randomUUID(), optionId = UUID.randomUUID();
    final String url = "/api/admin/getyourguide/environments/SANDBOX/products/" + productId;
    EditDraftProductHandler handler;
    GygDraftEditAdminController controller;
    MockMvc mvc;

    @BeforeEach void setup() {
        handler = mock(EditDraftProductHandler.class);
        controller = new GygDraftEditAdminController(handler, handler, handler, handler, handler);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var success = Result.<ProductView, Failure>success(new ProductView(productId, 4, ChannelEnvironment.SANDBOX,
                ProductContent.empty(), ProductState.DRAFT, Optional.empty(), List.of()));
        when(handler.execute(any(EditProductContentUseCase.Command.class))).thenReturn(success);
        when(handler.execute(any(AddDraftOptionUseCase.Command.class))).thenReturn(success);
        when(handler.execute(any(EditDraftOptionContentUseCase.Command.class))).thenReturn(success);
        when(handler.execute(any(RemoveDraftOptionUseCase.Command.class))).thenReturn(success);
        when(handler.execute(any(SplitDraftPickupOptionUseCase.Command.class))).thenReturn(success);
    }

    @Test void contentUsesTrustedActorAndVersionAndPreservesTranslations() throws Exception {
        mvc.perform(post(url + "/content").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "edit-1")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"expectedVersion":3,"content":{"title":{"ENGLISH":"New","GERMAN":"Neu"},"description":{},"mediaIds":[]}}
                    """)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(4));
        var capture = ArgumentCaptor.forClass(EditProductContentUseCase.Command.class);
        verify(handler).execute(capture.capture());
        assertThat(capture.getValue().expectedVersion()).isEqualTo(3);
        assertThat(capture.getValue().context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);
        assertThat(capture.getValue().content().title().raw()).hasSize(2);
    }

    @Test void optionActionsDispatchToTheirOwnUseCases() throws Exception {
        for (var path : List.of("/options", "/options/" + optionId + "/content", "/options/" + optionId + "/remove", "/options/" + optionId + "/split"))
            mvc.perform(post(url + path).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "action")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3}"))
                    .andExpect(status().isOk());
        verify(handler).execute(any(AddDraftOptionUseCase.Command.class));
        verify(handler).execute(any(EditDraftOptionContentUseCase.Command.class));
        verify(handler).execute(any(RemoveDraftOptionUseCase.Command.class));
        verify(handler).execute(any(SplitDraftPickupOptionUseCase.Command.class));
        verify(handler, never()).execute(any(EditProductContentUseCase.Command.class));
    }

    @Test void missingKeyAndMalformedVersionAreRejectedAtTheBoundary() throws Exception {
        mvc.perform(post(url + "/content").principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(url + "/content").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "edit")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":\"oops\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(handler);
    }

    @Test void staleVersionUsesConflictProblemResponse() throws Exception {
        when(handler.execute(any(EditProductContentUseCase.Command.class))).thenReturn(Result.failure(new ProductCreationRejected(
                FailureKind.VERSION_CONFLICT, "expectedVersion", "Reload the product").failure()));
        mvc.perform(post(url + "/content").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "edit")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test void everyActionRejectsMissingOrNonAdminAuthentication() {
        var customer = new JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(), List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        for (var auth : Arrays.asList(null, customer)) {
            assertThatThrownBy(() -> controller.content(ChannelEnvironment.SANDBOX, productId, "key", new GygDraftEditAdminController.ContentEdit(0L, ProductContent.empty()), auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.add(ChannelEnvironment.SANDBOX, productId, "key", new GygDraftEditAdminController.OptionAdd(0L, null), auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.wording(ChannelEnvironment.SANDBOX, productId, optionId, "key", new GygDraftEditAdminController.WordingEdit(0L, null, null), auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.remove(ChannelEnvironment.SANDBOX, productId, optionId, "key", new GygDraftEditAdminController.Versioned(0L), auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.split(ChannelEnvironment.SANDBOX, productId, optionId, "key", new GygDraftEditAdminController.SplitEdit(0L, List.of()), auth)).isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(handler);
    }
}
