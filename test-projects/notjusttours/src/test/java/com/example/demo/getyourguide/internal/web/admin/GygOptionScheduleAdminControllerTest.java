package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import java.time.*;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygOptionScheduleAdminControllerTest {
    final UUID productId=UUID.randomUUID(),optionId=UUID.randomUUID();
    final String url="/api/admin/getyourguide/environments/SANDBOX/products/"+productId+"/options/"+optionId+"/schedule";
    ConfigureOptionScheduleUseCase useCase;GygProductRepository products;OptionScheduleSourceGateway sources;GygOptionScheduleAdminController controller;MockMvc mvc;
    @BeforeEach void setup() {
        useCase=mock(ConfigureOptionScheduleUseCase.class);products=mock(GygProductRepository.class);sources=mock(OptionScheduleSourceGateway.class);
        controller=new GygOptionScheduleAdminController(useCase,products,sources);mvc=MockMvcBuilders.standaloneSetup(controller).build();
        when(useCase.execute(any())).thenReturn(Result.success(new ProductView(productId,1,ChannelEnvironment.SANDBOX,ProductContent.empty(),ProductState.DRAFT,Optional.empty(),List.of())));
    }
    @Test void bindsMultipleTimesDatesAndTrustedActor() throws Exception {
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key","schedule").contentType(MediaType.APPLICATION_JSON).content("""
          {"expectedVersion":0,"schedule":{"mode":"RESTRICT_SOURCE","startTimes":["08:00","14:00"],"dateRanges":[{"from":"2026-10-01","until":null}]}}
          """)).andExpect(status().isOk());
        var capture=ArgumentCaptor.forClass(ConfigureOptionScheduleUseCase.Command.class);verify(useCase).execute(capture.capture());
        assertThat(capture.getValue().context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);
        assertThat(capture.getValue().schedule().startTimes()).containsExactly(LocalTime.of(8,0),LocalTime.of(14,0));
    }
    @Test void rejectsMalformedModeTimeAndMissingKey() throws Exception {
        for(var json:List.of("{\"schedule\":{\"mode\":\"UNKNOWN\"}}","{\"schedule\":{\"mode\":\"RESTRICT_SOURCE\",\"startTimes\":[\"25:00\"]}}"))
            mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key","schedule").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }
    @Test void sourceReadHonorsProductAndOptionScopeAndNoStore() throws Exception {
        when(products.findById(ChannelEnvironment.SANDBOX,productId)).thenReturn(Optional.empty());
        mvc.perform(get(url+"/source").principal(GygProductAdminControllerTest.admin())).andExpect(status().isNotFound());
        verifyNoInteractions(sources);
        var p=GygProduct.createDraft(productId,ChannelEnvironment.SANDBOX,ProductContent.empty(),List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),new DraftAttendance(DraftAttendance.Kind.MEETING_POINT,null,null)),null,null)),UUID.randomUUID(),Instant.now());
        when(products.findById(ChannelEnvironment.SANDBOX,productId)).thenReturn(Optional.of(p));
        mvc.perform(get(url+"/source").principal(GygProductAdminControllerTest.admin())).andExpect(status().isNotFound());
        var child=p.snapshot().options().getFirst();
        when(sources.find(child.mapping().excursionId())).thenReturn(Optional.of(new OptionScheduleSourceGateway.Source("Europe/Berlin",List.of(LocalTime.NOON))));
        mvc.perform(get(url.replace(optionId.toString(),child.id().toString())+"/source").principal(GygProductAdminControllerTest.admin()))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.zoneId").value("Europe/Berlin"));
    }
    @Test void readAndWriteRejectMissingAndCustomerAuthentication() {
        var customer=new JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(),List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        for(var auth:Arrays.asList(null,customer)) {
            assertThatThrownBy(()->controller.source(ChannelEnvironment.SANDBOX,productId,optionId,auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->controller.configure(ChannelEnvironment.SANDBOX,productId,optionId,"key",new GygOptionScheduleAdminController.Request(0L,null),auth)).isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(useCase,products,sources);
    }
}
