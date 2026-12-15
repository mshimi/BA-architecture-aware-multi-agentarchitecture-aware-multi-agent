package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
/** Regression: enabling the legacy certification flag never fabricates discoverable products. */
class GygCertificationFlowTest {
    @Test void certificationIdsHaveNoFallbackWhenAbsentFromSavedDiscovery() throws Exception {
        var discovery=mock(DiscoverSupplierProductsUseCase.class);var prices=mock(QuerySupplierReferencePricesUseCase.class);
        when(discovery.get(any())).thenReturn(Result.failure(new Failure(FailureKind.NOT_FOUND,"Unknown",List.of())));when(discovery.list(any())).thenReturn(Result.success(new Page<>(List.of(),Optional.empty())));
        var props=new GygProperties("",null,null,null,null,null,null,new GygProperties.Certification(true),new GygProperties.Test("/gygtest",null,null),null);
        var mvc=MockMvcBuilders.standaloneSetup(new GygProductsController(props,discovery,prices,ChannelEnvironment.PRODUCTION,"Hurghada","EGY")).addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest").setControllerAdvice(new GygInboundExceptionAdvice()).build();
        for(var id:List.of("00000000-0000-4000-8000-000000000001:cert-individual","00000000-0000-4000-8000-000000000002:cert-group","00000000-0000-4000-8000-000000000003:cert-addons"))for(var suffix:List.of("","/pricing-categories","/addons"))mvc.perform(get("/gygtest/1/products/"+id+suffix)).andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
        mvc.perform(get("/gygtest/1/suppliers/notjusttours/products")).andExpect(jsonPath("$.data.products").isEmpty());verifyNoInteractions(prices);
    }
}
