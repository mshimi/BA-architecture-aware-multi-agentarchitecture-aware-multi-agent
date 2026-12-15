package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.time.*;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GygAvailabilityByCategoryTest {
    @Test void individualUsesCategoryBalancesAndPrivateAlwaysUsesGroupVacancies() throws Exception {
        var query=mock(QueryAvailabilityUseCase.class);
        var properties=new GygProperties("",null,null,null,null,null,null,null,null,new GygProperties.Availability(true));
        var mvc=MockMvcBuilders.standaloneSetup(new GygAvailabilityController(query,properties,ChannelEnvironment.SANDBOX)).build();
        for(var category:List.of(TicketCategory.ADULT,TicketCategory.GROUP)){
            when(query.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(new SupplierProductId("option"),List.of(GygInboundAvailabilityControllerTest.row(7,category)))));
            var result=mvc.perform(get("/1/get-availabilities").param("productId","option").param("fromDateTime","2026-09-16T00:00:00Z").param("toDateTime","2026-09-16T23:59:59Z")).andExpect(status().isOk());
            if(category==TicketCategory.GROUP)result.andExpect(jsonPath("$.data.availabilities[0].vacancies").value(7)).andExpect(jsonPath("$.data.availabilities[0].vacanciesByCategory").doesNotExist());
            else result.andExpect(jsonPath("$.data.availabilities[0].vacancies").doesNotExist()).andExpect(jsonPath("$.data.availabilities[0].vacanciesByCategory[0].vacancies").value(7));
        }
    }
}
