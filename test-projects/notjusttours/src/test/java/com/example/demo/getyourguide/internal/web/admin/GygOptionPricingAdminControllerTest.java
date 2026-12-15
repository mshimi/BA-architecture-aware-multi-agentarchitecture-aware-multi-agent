package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygOptionPricingAdminControllerTest {
    final UUID productId=UUID.randomUUID(),optionId=UUID.randomUUID();
    final String url="/api/admin/getyourguide/environments/SANDBOX/products/"+productId+"/options/"+optionId+"/pricing";
    ConfigureOptionPricingUseCase useCase;GygProductRepository products;OptionPricingSourceGateway sources;GygOptionPricingAdminController controller;MockMvc mvc;
    @BeforeEach void setup() {
        useCase=mock(ConfigureOptionPricingUseCase.class);products=mock(GygProductRepository.class);sources=mock(OptionPricingSourceGateway.class);
        controller=new GygOptionPricingAdminController(useCase,products,sources);mvc=MockMvcBuilders.standaloneSetup(controller).build();
        when(useCase.execute(any())).thenReturn(Result.success(new ProductView(productId,1,ChannelEnvironment.SANDBOX,ProductContent.empty(),ProductState.DRAFT,Optional.empty(),List.of())));
    }
    @Test void bindsExactDecimalAndTrustedVersionAndActor() throws Exception {
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key","prices").contentType(MediaType.APPLICATION_JSON).content("""
          {"expectedVersion":0,"pricing":{"mode":"MANAGED","currency":"EUR","prices":[{"category":"ADULT","amount":"123456789012345.67"}]}}
          """)).andExpect(status().isOk());
        var capture=ArgumentCaptor.forClass(ConfigureOptionPricingUseCase.Command.class);verify(useCase).execute(capture.capture());
        assertThat(capture.getValue().context().actorId()).isEqualTo(GygProductAdminControllerTest.ACTOR);
        assertThat(capture.getValue().pricing().prices().getFirst().amount()).isEqualByComparingTo("123456789012345.67");
    }
    @Test void malformedCurrencyAndMissingKeyAreRejected() throws Exception {
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).header("Idempotency-Key","prices").contentType(MediaType.APPLICATION_JSON).content("""
          {"expectedVersion":0,"pricing":{"mode":"MANAGED","currency":"BOGUS","prices":[]}}
          """)).andExpect(status().isBadRequest());
        mvc.perform(post(url).principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());verifyNoInteractions(useCase);
    }
    @Test void readsAreScopedAndMissingSourceDoesNotReturnAnotherOptionsProfile() throws Exception {
        when(products.findById(ChannelEnvironment.SANDBOX,productId)).thenReturn(Optional.empty());
        mvc.perform(get(url+"/source").principal(GygProductAdminControllerTest.admin())).andExpect(status().isNotFound());verifyNoInteractions(sources);
    }
    @Test void readAndWriteRequireAdmin() {
        var customer=new JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(),List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        for(var auth:Arrays.asList(null,customer)) {
            assertThatThrownBy(()->controller.source(ChannelEnvironment.SANDBOX,productId,optionId,auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->controller.configure(ChannelEnvironment.SANDBOX,productId,optionId,"key",new GygOptionPricingAdminController.Request(0L,null),auth)).isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(useCase,products,sources);
    }
}
