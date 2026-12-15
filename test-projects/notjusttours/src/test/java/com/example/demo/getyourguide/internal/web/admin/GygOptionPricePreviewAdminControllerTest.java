package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygOptionPricePreviewAdminControllerTest {
    @Test void trustedAdminStructuredPartyAndNoStoreWithoutCommandKey() throws Exception {
        var useCase=mock(PreviewOptionPriceUseCase.class);when(useCase.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.VERSION_CONFLICT,"Refresh",List.of())));
        var mvc=MockMvcBuilders.standaloneSetup(new GygOptionPricePreviewAdminController(useCase)).build();
        mvc.perform(post("/api/admin/getyourguide/environments/SANDBOX/products/"+UUID.randomUUID()+"/options/"+UUID.randomUUID()+"/pricing/preview")
            .principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON).content("""
                {"expectedVersion":2,"date":"2026-10-01","time":"08:00","adults":2,"childAges":[5],"quantities":[]}
                """)).andExpect(status().isConflict()).andExpect(header().string("Cache-Control","no-store"));
        var capture=org.mockito.ArgumentCaptor.forClass(PreviewOptionPriceUseCase.Query.class);verify(useCase).execute(capture.capture());
        assertThat(capture.getValue().context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);assertThat(capture.getValue().childAges()).containsExactly(5);
    }
    @Test void unauthenticatedAndNonAdminAreRejectedBeforeCalculation() {
        var useCase=mock(PreviewOptionPriceUseCase.class);var controller=new GygOptionPricePreviewAdminController(useCase);
        var customer=new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(),List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CUSTOMER")));
        for(var auth:Arrays.asList(null,customer))assertThatThrownBy(()->controller.preview(ChannelEnvironment.SANDBOX,UUID.randomUUID(),UUID.randomUUID(),new GygOptionPricePreviewAdminController.Request(2L,null,null,2,List.of(),List.of()),auth)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(useCase);
    }
}
