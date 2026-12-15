package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.RecordRemoteLinksUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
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

class GygRemoteLinksAdminControllerTest {
    final UUID product = UUID.randomUUID(), option = UUID.randomUUID();
    final String url = "/api/admin/getyourguide/environments/PRODUCTION/products/" + product + "/remote-links";
    final RecordRemoteLinksUseCase links = mock(RecordRemoteLinksUseCase.class);
    final GygRemoteLinksAdminController controller = new GygRemoteLinksAdminController(links);
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        when(links.execute(any())).thenReturn(Result.success(new RecordRemoteLinksUseCase.Response(
                new ProductView(product, 2, ChannelEnvironment.PRODUCTION, ProductContent.empty(), ProductState.DRAFT,
                        Optional.empty(), List.of()), List.of(new RecordRemoteLinksUseCase.LinkVerification(Optional.of(option), false, "Unverified")))));
    }
    @Test void carriesBothIdentitiesVersionAndAdministratorAndReturnsVerification() throws Exception {
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "link")
                .contentType("application/json").content("""
                    {"expectedVersion":1,"remoteActivityId":1488125,"options":[{"optionId":"%s","remoteOptionId":2273444}]}
                    """.formatted(option)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.product.version").value(2))
                .andExpect(jsonPath("$.verification[0].remotelyVerified").value(false));
        var capture = ArgumentCaptor.forClass(RecordRemoteLinksUseCase.Command.class);
        verify(links).execute(capture.capture());
        var c = capture.getValue();
        assertThat(c.context().environment()).isEqualTo(ChannelEnvironment.PRODUCTION);
        assertThat(c.context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);
        assertThat(c.context().commandKey()).contains("link");
        assertThat(c.productId()).isEqualTo(product);
        assertThat(c.expectedVersion()).isEqualTo(1);
        assertThat(c.remoteActivityId()).contains(1488125L);
        assertThat(c.options()).containsExactly(new RecordRemoteLinksUseCase.OptionLinkInput(option, 2273444));
    }
    @Test void requiresIdempotencyKeyAndValidJsonIds() throws Exception {
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "link")
                .contentType("application/json").content("{\"remoteActivityId\":\"not-an-id\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(links);
    }
    @Test void rejectsAnonymousAndNonAdminBeforeCallingUseCase() {
        var request = new GygRemoteLinksAdminController.Request(1L, java.math.BigDecimal.valueOf(100), List.of());
        var customer = new JwtAuthenticationToken(Jwt.withTokenValue("test").header("alg", "none")
                .subject(UUID.randomUUID().toString()).build(), List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        assertThatThrownBy(() -> controller.record(ChannelEnvironment.PRODUCTION, product, "key", request, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.record(ChannelEnvironment.PRODUCTION, product, "key", request, customer))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(links);
    }
    @Test void preservesValidationAndVersionConflictResponses() throws Exception {
        for (var kind : List.of(FailureKind.VERSION_CONFLICT, FailureKind.INVALID_INPUT, FailureKind.REFERENCE_MISMATCH)) {
            when(links.execute(any())).thenReturn(Result.failure(new Failure(kind, "Cannot save", List.of())));
            mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "link")
                    .contentType("application/json").content("{\"expectedVersion\":1}"))
                    .andExpect(status().is(kind == FailureKind.VERSION_CONFLICT ? 409 : 400))
                    .andExpect(jsonPath("$.code").value(kind.name()));
        }
    }

    @Test void rejectsFractionalAndOverflowingIdsRatherThanRoundingThem() throws Exception {
        for (var value : List.of("2273444.9", "9223372036854775808")) {
            for (var body : List.of("{\"remoteActivityId\":" + value + "}",
                    "{\"options\":[{\"optionId\":\"" + option + "\",\"remoteOptionId\":" + value + "}]}"))
                mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "link")
                        .contentType("application/json").content(body))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(links);
    }
}
