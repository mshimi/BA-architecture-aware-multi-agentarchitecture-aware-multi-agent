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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygProductAdminControllerTest {
    static final String URL = "/api/admin/getyourguide/environments/SANDBOX/products";
    static final UUID ACTOR = UUID.randomUUID();
    CreateDraftProductUseCase empty;
    CreateProductFromExcursionUseCase single;
    CreateProductFromExcursionsUseCase multiple;
    GygProductAdminController controller;
    MockMvc mvc;

    @BeforeEach void setup() {
        empty = mock(CreateDraftProductUseCase.class);
        single = mock(CreateProductFromExcursionUseCase.class);
        multiple = mock(CreateProductFromExcursionsUseCase.class);
        controller = new GygProductAdminController(empty, single, multiple);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var result = Result.<ProductView, Failure>success(new ProductView(UUID.randomUUID(), 0,
                ChannelEnvironment.SANDBOX, ProductContent.empty(), ProductState.DRAFT, Optional.empty(), List.of()));
        when(empty.execute(any())).thenReturn(result);
        when(single.execute(any())).thenReturn(result);
        when(multiple.execute(any())).thenReturn(result);
    }

    @Test void emptyCreationUsesTrustedActorAndPreservesTranslatedInput() throws Exception {
        mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", "request-1")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"mode":"EMPTY","content":{"title":{"ENGLISH":"Cairo","GERMAN":"Kairo"},"description":{}}}
                    """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.options").isEmpty());
        var capture = ArgumentCaptor.forClass(CreateDraftProductUseCase.Command.class);
        verify(empty).execute(capture.capture());
        assertThat(capture.getValue().context().actorId()).isEqualTo(ACTOR);
        assertThat(capture.getValue().context().commandKey()).contains("request-1");
        assertThat(capture.getValue().initialContent().orElseThrow().title().raw()).hasSize(2);
    }

    @Test void sourceBasedModesDispatchWithoutRunningTheEmptyCreationHandler() throws Exception {
        for (String mode : List.of("FROM_EXCURSION", "FROM_EXCURSIONS"))
            mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", mode)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"" + mode + "\"}"))
                    .andExpect(status().isCreated());
        verify(single).execute(any());
        verify(multiple).execute(any());
        verifyNoInteractions(empty);
    }

    @Test void missingCommandKeyAndMalformedSourcesAreRejectedBeforeApplicationCode() throws Exception {
        mvc.perform(post(URL).principal(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"EMPTY\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", "bad")
                .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"FROM_EXCURSION\",\"sourceExcursionId\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(empty, single, multiple);
    }

    @Test void emptyCreationCannotSilentlyDiscardCopySelections() throws Exception {
        mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", "copy")
                .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"EMPTY\",\"copy\":{\"title\":true,\"description\":false,\"mediaIds\":[]}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(empty, single, multiple);
    }

    @Test void conflictingRetriesUseTheSharedProblemContract() throws Exception {
        when(empty.execute(any())).thenReturn(Result.failure(new ProductCreationRejected(
                FailureKind.IDEMPOTENCY_CONFLICT, "commandKey", "Different request").failure()));
        mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", "duplicate")
                .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"EMPTY\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.issues[0].field").value("commandKey"));
    }

    @Test void nonAdminAndMissingPrincipalCannotCreateProducts() {
        var jwt = Jwt.withTokenValue("test").header("alg", "none").subject(ACTOR.toString()).build();
        var customer = new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        var request = new ProductCreation.Draft(ProductCreation.Mode.EMPTY, null, null, null, List.of());
        assertThatThrownBy(() -> controller.create(ChannelEnvironment.SANDBOX, "key", request, customer))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.create(ChannelEnvironment.SANDBOX, "key", request, null))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(empty, single, multiple);
    }

    @Test void groupedPickupJsonReachesTheUseCaseWithItsExplicitPolicy() throws Exception {
        UUID source = UUID.randomUUID(), south = UUID.randomUUID(), north = UUID.randomUUID();
        mvc.perform(post(URL).principal(admin()).header("Idempotency-Key", "group")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"mode":"FROM_EXCURSION","sourceExcursionId":"%s","options":[{
                      "excursionId":"%s","areaId":null,"title":{"ENGLISH":"Marsa Alam"},
                      "pickupGroup":{"areaIds":["%s","%s"],"pricingPolicy":"HIGHEST_PRICE"}
                    }]}
                    """.formatted(source, source, south, north)))
                .andExpect(status().isCreated());
        var capture = ArgumentCaptor.forClass(CreateProductFromExcursionUseCase.Command.class);
        verify(single).execute(capture.capture());
        var option = capture.getValue().draft().options().getFirst();
        assertThat(option.areaId()).isNull();
        assertThat(option.pickupGroup().areaIds()).containsExactly(south, north);
        assertThat(option.pickupGroup().pricingPolicy()).isEqualTo(PickupGroup.PricingPolicy.HIGHEST_PRICE);
    }

    static JwtAuthenticationToken admin() {
        return new JwtAuthenticationToken(Jwt.withTokenValue("test").header("alg", "none").subject(ACTOR.toString()).build(),
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
}
