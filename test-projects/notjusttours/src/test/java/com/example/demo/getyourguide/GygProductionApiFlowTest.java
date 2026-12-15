package com.example.demo.getyourguide;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.iam.*;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.language.Language;
import jakarta.servlet.http.Cookie;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
/** Full real admin/domain/SQL/protocol path. Only external source facts are stubbed. Testcontainers DB. */
@SpringBootTest(properties={"app.getyourguide.inbound.username=production-flow","app.getyourguide.inbound.password=production-flow-secret",
    "app.getyourguide.base-path=","app.getyourguide.test.base-path=/flow-test","app.getyourguide.push.enabled=false","app.getyourguide.availability.by-category=false"})
@AutoConfigureMockMvc @Transactional
class GygProductionApiFlowTest {
    @Autowired List<com.example.demo.shared.cron.CronJob> cronJobs;
    @Autowired MockMvc mvc;@Autowired TokenService tokens;@Autowired GygProductRepository products;
    @MockitoBean ProductSourceGateway productSource;@MockitoBean OptionPricingSourceGateway pricingSource;
    @MockitoBean OptionScheduleSourceGateway schedules;@MockitoBean OptionNetQuoteGateway costs;
    @MockitoBean(name="environmentRoutedSeatGateway") SourceSeatAvailabilityGateway seats;
    final JsonMapper json=JsonMapper.builder().build();final UUID source=UUID.randomUUID();
    final String base="/api/admin/getyourguide/environments/PRODUCTION";
    String admin;UUID product,option;final LocalDate date=LocalDate.now(ZoneOffset.UTC).plusDays(30);
    MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request){return request.header("Authorization","Bearer "+admin).cookie(new Cookie("XSRF-TOKEN","flow-csrf")).header("X-XSRF-TOKEN","flow-csrf").header("Idempotency-Key",UUID.randomUUID().toString()).contentType("application/json");}
    JsonNode command(String path,Object body)throws Exception{return json.readTree(mvc.perform(auth(post(path)).content(json.writeValueAsString(body))).andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString());}
    long version(){return products.findById(ChannelEnvironment.PRODUCTION,product).orElseThrow().version();}
    String productPath(){return base+"/products/"+product;}
    String optionPath(){return productPath()+"/options/"+option;}
    JsonNode supplier(String path,Map<String,Object> data)throws Exception {
        return json.readTree(mvc.perform(post("/1/"+path).header("Authorization",basic()).contentType("application/json").content(json.writeValueAsString(Map.of("data",data))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").doesNotExist()).andReturn().getResponse().getContentAsString()).path("data");
    }
    String basic(){return "Basic "+Base64.getEncoder().encodeToString("production-flow:production-flow-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    @ParameterizedTest @ValueSource(booleans={false,true})
    void adminCreatesConfiguresEnablesThenSupplierReservesBooksAndCancels(boolean privateGroup)throws Exception {
        admin=tokens.issue(new AuthenticatedUser(UUID.randomUUID(),new Email("flow@example.com"),"Flow admin",Role.ADMIN,null,false));
        var title=new Translated<String>(Map.of(Language.ENGLISH,"Production protocol test"));
        when(productSource.find(source)).thenReturn(Optional.of(new ProductSourceGateway.Source(source,title,title,List.of(),false,false,"Test marina",List.of())));
        when(pricingSource.find(source)).thenReturn(Optional.of(new OptionPricingSourceGateway.Source(Currency.USD,privateGroup,0,false,1,20,List.of())));
        when(schedules.find(source)).thenReturn(Optional.of(new OptionScheduleSourceGateway.Source("UTC",List.of(LocalTime.of(9,0)))));
        var cost=new Money(new BigDecimal("70"),Currency.USD);var zero=new Money(BigDecimal.ZERO,Currency.USD);
        when(costs.quote(any(),any(),any(),anyInt(),anyList())).thenReturn(Result.success(new OptionNetQuoteGateway.Quote("UTC",false,source,source,cost,zero,List.of(new PreviewPriceCalculation.NetLine("Adult",1,cost,zero)))));
        var now=Instant.now();
        when(seats.fetch(any())).thenAnswer(i->{SourceSeatAvailabilityGateway.Query q=i.getArgument(0);return new SourceSeatAvailabilityGateway.Outcome(new SourceSeatSnapshot(q.environment(),source,q.date(),ZoneId.of("UTC"),SourceSeatSnapshot.Scope.DAY_POOL,now.toEpochMilli(),now,now.plusSeconds(1800),SourceSeatSnapshot.Origin.LIVE,true,List.of(LocalTime.of(9,0)),Map.of("DAY",new SourceSeatSnapshot.Seats(20,0))),null);});
        var created=command(base+"/products",Map.of("mode","FROM_EXCURSION","sourceExcursionId",source,"copy",Map.of("title",true,"description",false,"mediaIds",List.of()),"options",List.of(Map.of("excursionId",source))));
        product=UUID.fromString(created.path("id").asText());option=UUID.fromString(created.path("options").get(0).path("id").asText());String supplierId=created.path("options").get(0).path("supplierProductId").path("value").asText();
        if(supplierId.isBlank())supplierId=products.findById(ChannelEnvironment.PRODUCTION,product).orElseThrow().snapshot().options().getFirst().supplierProductId().value();
        mvc.perform(auth(put(base+"/configuration")).content("{\"expectedVersion\":-1,\"commissionPercentage\":30,\"minimumLeadHours\":0}" )).andExpect(status().isOk());
        command(optionPath()+"/rules/attendance",Map.of("expectedVersion",version()));
        command(optionPath()+"/schedule",Map.of("expectedVersion",version(),"schedule",Map.of("mode","INHERIT_SOURCE")));
        if(privateGroup)command(optionPath()+"/private-package",Map.of("expectedVersion",version(),"maximumParticipants",8,"copy",false));
        command(optionPath()+"/pricing",Map.of("expectedVersion",version(),"pricing",Map.of("mode","FROM_SOURCE","currency","USD","percentage",10,"adjustmentMethod","PROFIT_AFTER_COMMISSION","roundingMode","CEILING")));
        String poolId;
        if(privateGroup) {
            command(optionPath()+"/private-package/prepare",Map.of("expectedVersion",version(),"expectedInventoryVersion",-1,"date",date.toString(),"startTimes",List.of("09:00"),"capacity",Map.of("resources",10,"participantsPerResource",8)));
            poolId=GygInventoryPool.canonicalId(ChannelEnvironment.PRODUCTION,source).toString();
        } else {
        command(optionPath()+"/rules/ticketing",Map.of("expectedVersion",version(),"tickets",Map.of("mode","INDIVIDUAL","participants",Map.of("minimum",1,"maximum",20),"categories",List.of(Map.of("category","ADULT","ages",Map.of("from",0,"to",120),"ticketsPerBooking",Map.of("minimum",1,"maximum",20),"sourceFare","ADULT")))));
        var pool=command(productPath()+"/inventory",Map.of("expectedVersion",version(),"excursionId",source,"optionIds",List.of(option),"label","Protocol flow seats","date",date.toString()));
        poolId=pool.path("id").asText();command(base+"/inventory/"+poolId+"/refresh",Map.of("date",date.toString()));
        command(base+"/inventory/"+poolId+"/configure",Map.of("expectedVersion",pool.path("version").asLong(),"label","Protocol flow seats","limit",Map.of("mode","CAPPED","seats",10),"paused",false,"date",date.toString()));
        }
        command(optionPath()+"/enable",Map.of("expectedVersion",version()));command(productPath()+"/enable",Map.of("expectedVersion",version()));
        if(!privateGroup)command(base+"/inventory/"+poolId+"/refresh",Map.of("date",date.toString()));
        String start=date+"T09:00:00+00:00";
        mvc.perform(get("/1/get-availabilities").header("Authorization",basic()).param("productId",supplierId).param("fromDateTime",start).param("toDateTime",start)).andExpect(jsonPath("$.data.availabilities[0].vacancies").value(10));
        var request=new HashMap<String,Object>();request.put("productId",supplierId);request.put("dateTime",start);request.put("gygBookingReference","FLOW-"+product);request.put("gygActivityReference","test-activity");request.put("bookingItems",List.of(Map.of("category","ADULT","count",2,"retailPrice",11000)));
        if(privateGroup) {
            request.put("bookingItems",List.of(Map.of("category","GROUP","count",1,"groupSize",4,"retailPrice",11000)));
            mvc.perform(get("/1/products/"+supplierId+"/pricing-categories").header("Authorization",basic()))
                .andExpect(jsonPath("$.data.pricingCategories[0].category").value("GROUP"));
            verifyNoInteractions(seats);
        }
        var hold=supplier("reserve",request);request.put("reservationReference",hold.path("reservationReference").asText());request.put("currency","USD");
        var booking=supplier("book",request);org.assertj.core.api.Assertions.assertThat(booking.path("tickets").size()).isEqualTo(privateGroup?1:2);
        supplier("cancel-booking",Map.of("bookingReference",booking.path("bookingReference").asText(),"productId",supplierId,"gygBookingReference",request.get("gygBookingReference")));
        mvc.perform(get("/1/get-availabilities").header("Authorization",basic()).param("productId",supplierId).param("fromDateTime",start).param("toDateTime",start)).andExpect(jsonPath("$.data.availabilities[0].vacancies").value(10));
    }
    @Test void allFiveAvailabilityJobsAreRegisteredAndProtected()throws Exception {
        var names=List.of("gyg-expire-holds","gyg-push-availability","gyg-refresh-seats","gyg-refresh-seats-far","gyg-prepare-horizon");
        org.assertj.core.api.Assertions.assertThat(cronJobs.stream().map(com.example.demo.shared.cron.CronJob::name).toList()).containsAll(names);
        for(var name:names)mvc.perform(post("/internal/cron/"+name)).andExpect(status().isUnauthorized());
    }
}
