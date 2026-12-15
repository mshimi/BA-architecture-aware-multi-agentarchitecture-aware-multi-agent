package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.DisableOrArchiveSalesUseCase.Operation;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygSalesLifecycleAdminControllerTest {
    final UUID productId = UUID.randomUUID(), optionId = UUID.randomUUID();
    final String url = "/api/admin/getyourguide/environments/SANDBOX/products/" + productId;
    EnableLocalSalesUseCase enable;
    DisableOrArchiveSalesUseCase lifecycle;
    MockMvc mvc;

    @BeforeEach void setup() {
        enable = mock(EnableLocalSalesUseCase.class);
        lifecycle = mock(DisableOrArchiveSalesUseCase.class);
        mvc = MockMvcBuilders.standaloneSetup(new GygSalesLifecycleAdminController(enable, lifecycle)).build();
        var view = new ProductView(productId, 4, ChannelEnvironment.SANDBOX, ProductContent.empty(), ProductState.ENABLED, Optional.empty(), List.of());
        when(enable.execute(any())).thenReturn(Result.success(new EnableLocalSalesUseCase.Response(view, new EligibilityReport(true, List.of()))));
        when(lifecycle.execute(any())).thenReturn(Result.success(view));
    }

    @Test void enableAnswersTheProductAndItsEligibilityForBothTargets() throws Exception {
        mvc.perform(post(url + "/enable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "enable-1")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.product.version").value(4)).andExpect(jsonPath("$.eligibility.eligible").value(true));
        mvc.perform(post(url + "/options/" + optionId + "/enable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "enable-2")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3}")).andExpect(status().isOk());
        var capture = ArgumentCaptor.forClass(EnableLocalSalesUseCase.Command.class);
        verify(enable, times(2)).execute(capture.capture());
        assertThat(capture.getAllValues().get(0).target()).isEqualTo(new ProductTarget(productId));
        assertThat(capture.getAllValues().get(1).target()).isEqualTo(new OptionTarget(productId, optionId));
        assertThat(capture.getAllValues().get(0).expectedVersion()).isEqualTo(3);
        assertThat(capture.getAllValues().get(0).context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);
        assertThat(capture.getAllValues().get(0).context().commandKey()).contains("enable-1");
        verifyNoInteractions(lifecycle);
    }

    @Test void disableAndArchiveCarryTheReasonAndOperation() throws Exception {
        for (var path : List.of("/disable", "/archive", "/options/" + optionId + "/disable", "/options/" + optionId + "/archive"))
            mvc.perform(post(url + path).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "change")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3,\"reason\":\"Season closed\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(4));
        var capture = ArgumentCaptor.forClass(DisableOrArchiveSalesUseCase.Command.class);
        verify(lifecycle, times(4)).execute(capture.capture());
        assertThat(capture.getAllValues()).extracting(DisableOrArchiveSalesUseCase.Command::operation)
                .containsExactly(Operation.DISABLE, Operation.ARCHIVE, Operation.DISABLE, Operation.ARCHIVE);
        assertThat(capture.getAllValues()).extracting(DisableOrArchiveSalesUseCase.Command::target)
                .containsExactly(new ProductTarget(productId), new ProductTarget(productId), new OptionTarget(productId, optionId), new OptionTarget(productId, optionId));
        assertThat(capture.getAllValues()).allSatisfy(command -> assertThat(command.reason()).isEqualTo("Season closed"));
        verifyNoInteractions(enable);
    }

    @Test void readinessAndStateFailuresKeepTheirProblemShapes() throws Exception {
        var issues = List.of(new Issue("TICKETING_MISSING", "ticketing", "Configure ticket categories"));
        when(enable.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.NOT_READY, "The option is not ready for sales", issues)));
        mvc.perform(post(url + "/options/" + optionId + "/enable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "k")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("NOT_READY")).andExpect(jsonPath("$.issues[0].code").value("TICKETING_MISSING"));
        when(lifecycle.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.INVALID_STATE, "Product sales are already disabled", List.of())));
        mvc.perform(post(url + "/disable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "k")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3,\"reason\":\"x\"}")).andExpect(status().isConflict());
        when(enable.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.INELIGIBLE, "Live seat coordination is not connected",
                List.of(new Issue("LIVE_SEATS_NOT_CONNECTED", "environment", "Live seat coordination is not connected")))));
        mvc.perform(post(url + "/enable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "k")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.issues[0].code").value("LIVE_SEATS_NOT_CONNECTED"));
    }

    @Test void missingKeyIsRejectedAndAMissingVersionReachesTheHandlerAsMinusOne() throws Exception {
        mvc.perform(post(url + "/enable").principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(enable);
        mvc.perform(post(url + "/enable").principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key", "k")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        var capture = ArgumentCaptor.forClass(EnableLocalSalesUseCase.Command.class);
        verify(enable).execute(capture.capture());
        assertThat(capture.getValue().expectedVersion()).isEqualTo(-1);
    }
}
