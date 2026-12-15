package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.language.Language;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class GygInboundProductsControllerTest {
    DiscoverSupplierProductsUseCase discovery=mock(DiscoverSupplierProductsUseCase.class);QuerySupplierReferencePricesUseCase prices=mock(QuerySupplierReferencePricesUseCase.class);MockMvc mvc;
    @BeforeEach void setup(){var props=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);mvc=MockMvcBuilders.standaloneSetup(new GygProductsController(props,discovery,prices,ChannelEnvironment.PRODUCTION,"Hurghada","EGY")).addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest").setControllerAdvice(new GygInboundExceptionAdvice()).build();}
    SupplierOptionView view(boolean group){
        TicketingPolicy tickets=group?new TicketingPolicy.Group(new QuantityRange(2,8),new QuantityRange(1,1)):new TicketingPolicy.Individual(List.of(new CategoryDefinition(TicketCategory.ADULT,new AgeRange(13,120),new QuantityRange(1,null),SourceFare.ADULT),new CategoryDefinition(TicketCategory.CHILD,new AgeRange(3,12),new QuantityRange(0,5),SourceFare.CHILD_BY_AGE)),new QuantityRange(1,null));
        return view(tickets);
    }
    SupplierOptionView view(TicketingPolicy tickets){
        var config=new OptionConfiguration(null,null,null,tickets,null,null,null,null);
        return new SupplierOptionView(UUID.randomUUID(),new ProductContent(new Translated<>(Map.of(Language.ENGLISH,"Cairo")),new Translated<>(Map.of(Language.ENGLISH,"Saved description")),List.of()),new OptionView(UUID.randomUUID(),new SupplierProductId("gyg-saved"),new Translated<>(Map.of(Language.ENGLISH,"Cairo from Hurghada")),null,OptionState.DRAFT,1,null,Optional.of(config),Optional.empty(),null));
    }
    CategoryRetailPrice price(TicketCategory category,String amount){return new CategoryRetailPrice(category,new Money(new BigDecimal(amount),com.example.demo.shared.domain.money.Currency.USD),null);}
    @Test void listCollectsAllPagesUsingOptionIdsAndConfiguredSupplier() throws Exception {
        var v=view(false);when(discovery.list(any())).thenReturn(Result.success(new Page<>(List.of(v),Optional.of("next"))),Result.success(new Page<>(List.of(),Optional.empty())));
        mvc.perform(get("/gygtest/1/suppliers/notjusttours/products/")).andExpect(status().isOk()).andExpect(jsonPath("$.data.products[0].productId").value("gyg-saved")).andExpect(jsonPath("$.data.products[0].productTitle").value("Cairo from Hurghada")).andExpect(jsonPath("$.data.supplierName").value("NotJustTours"));verify(discovery,times(2)).list(argThat(q->q.environment()==ChannelEnvironment.SANDBOX));
    }
    @Test void detailsUseSavedWordingBoundsAndTheConfiguredDestinationFallback() throws Exception {
        when(discovery.get(any())).thenReturn(Result.success(view(false)));
        mvc.perform(get("/gygtest/1/products/gyg-saved")).andExpect(jsonPath("$.data.productTitle").value("Cairo from Hurghada")).andExpect(jsonPath("$.data.productDescription").value("Saved description"))
            .andExpect(jsonPath("$.data.destinationLocation.city").value("Hurghada")).andExpect(jsonPath("$.data.destinationLocation.country").value("EGY"))
            .andExpect(jsonPath("$.data.configuration.participantsConfiguration.min").value(1))
            .andExpect(jsonPath("$.data.configuration.participantsConfiguration.max").value(org.hamcrest.Matchers.nullValue()));verifyNoInteractions(prices);
    }
    @Test void detailsUseTheSnapshotDestinationClipWordingAndReportGroupsPerBooking() throws Exception {
        var v=view(false);
        var mapped=new SupplierOptionView(v.productId(),new ProductContent(v.productContent().title(),new Translated<>(Map.of(Language.ENGLISH,"word ".repeat(150).strip())),List.of()),
            new OptionView(v.option().id(),v.option().supplierProductId(),v.option().title(),null,OptionState.DRAFT,1,new ExcursionMapping(UUID.randomUUID(),null,null,new Destination("Cairo","EGY")),v.option().configuration(),Optional.empty(),null));
        when(discovery.get(any())).thenReturn(Result.success(mapped));
        var body=mvc.perform(get("/gygtest/1/products/gyg-saved")).andExpect(jsonPath("$.data.destinationLocation.city").value("Cairo")).andExpect(jsonPath("$.data.destinationLocation.country").value("EGY")).andReturn().getResponse().getContentAsString();
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(body,"$.data.productDescription")).hasSizeLessThanOrEqualTo(512).endsWith("word");
        when(discovery.get(any())).thenReturn(Result.success(view(true)));
        mvc.perform(get("/gygtest/1/products/gyg-saved")).andExpect(jsonPath("$.data.configuration.participantsConfiguration.min").value(1)).andExpect(jsonPath("$.data.configuration.participantsConfiguration.max").value(1));
    }
    @Test void individualCategoriesUseSavedAgesBoundsAndZeroPriceTicketRules() throws Exception {
        when(discovery.get(any())).thenReturn(Result.success(view(false)));when(prices.execute(any())).thenReturn(Result.success(List.of(price(TicketCategory.ADULT,"124.15"),price(TicketCategory.CHILD,"0"))));
        mvc.perform(get("/gygtest/1/products/gyg-saved/pricing-categories/")).andExpect(jsonPath("$.data.pricingCategories[0].ageFrom").value(13)).andExpect(jsonPath("$.data.pricingCategories[0].price[0].price").value(12415)).andExpect(jsonPath("$.data.pricingCategories[1].maxTicketAmount").value(5)).andExpect(jsonPath("$.data.pricingCategories[1].bookingCategory").value("FREE_TICKET_REQUIRED")).andExpect(jsonPath("$.data.pricingCategories[1].price").isEmpty());
    }
    @Test void privateCategoriesKeepGroupQuantitySeparateFromParticipantSize() throws Exception {
        when(discovery.get(any())).thenReturn(Result.success(view(true)));when(prices.execute(any())).thenReturn(Result.success(List.of(price(TicketCategory.GROUP,"345.72"))));
        mvc.perform(get("/gygtest/1/products/gyg-saved/pricing-categories")).andExpect(jsonPath("$.data.pricingCategories[0].category").value("GROUP")).andExpect(jsonPath("$.data.pricingCategories[0].maxTicketAmount").value(1)).andExpect(jsonPath("$.data.pricingCategories[0].groupSizeMin").value(2)).andExpect(jsonPath("$.data.pricingCategories[0].groupSizeMax").value(8)).andExpect(jsonPath("$.data.pricingCategories[0].price[0].price").value(34572));
    }
    @ParameterizedTest
    @ValueSource(strings = {"124.15", "0"})
    void catalogAdultRangeHasNoUpperAgeForPaidAndFreeTickets(String amount) throws Exception {
        var saved = (TicketingPolicy.Individual) view(false).option().configuration().orElseThrow().ticketing();
        var catalog = new TicketingPolicy.Individual(saved.categories(), saved.participantsPerBooking(), true);
        when(discovery.get(any())).thenReturn(Result.success(view(catalog)));
        when(prices.execute(any())).thenReturn(Result.success(List.of(price(TicketCategory.ADULT, amount), price(TicketCategory.CHILD, "0"))));

        var response = mvc.perform(get("/1/products/gyg-saved/pricing-categories"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pricingCategories[0].ageFrom").value(13))
            .andExpect(jsonPath("$.data.pricingCategories[0].ageTo").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.data.pricingCategories[0].maxTicketAmount").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.data.pricingCategories[1].ageFrom").value(3))
            .andExpect(jsonPath("$.data.pricingCategories[1].ageTo").value(12));
        if (amount.equals("0")) response
            .andExpect(jsonPath("$.data.pricingCategories[0].bookingCategory").value("FREE_TICKET_REQUIRED"))
            .andExpect(jsonPath("$.data.pricingCategories[0].price").isEmpty());
        else response
            .andExpect(jsonPath("$.data.pricingCategories[0].bookingCategory").value("STANDARD"))
            .andExpect(jsonPath("$.data.pricingCategories[0].price[0].price").value(12415));
        // The mapping changes only the response, not saved catalog ticket rules.
        assertThat(catalog.categories().getFirst().ages().to()).isEqualTo(120);
    }
    @ParameterizedTest
    @ValueSource(ints = {65, 99, 120})
    void explicitlyConfiguredAdultMaximumIsPreserved(int maximumAge) throws Exception {
        var tickets = new TicketingPolicy.Individual(List.of(new CategoryDefinition(TicketCategory.ADULT,
            new AgeRange(13, maximumAge), new QuantityRange(1, null), SourceFare.ADULT)), new QuantityRange(1, null));
        when(discovery.get(any())).thenReturn(Result.success(view(tickets)));
        when(prices.execute(any())).thenReturn(Result.success(List.of(price(TicketCategory.ADULT, "124.15"))));
        mvc.perform(get("/gygtest/1/products/gyg-saved/pricing-categories"))
            .andExpect(jsonPath("$.data.pricingCategories[0].ageTo").value(maximumAge));
    }
    @Test void addonsValidateOptionAndReturnEmptyWithoutPriceDependency() throws Exception {
        when(discovery.get(any())).thenReturn(Result.success(view(false)));mvc.perform(get("/1/products/gyg-saved/addons?environment=SANDBOX")).andExpect(content().json("{\"data\":{\"addons\":[]}}"));verify(discovery).get(argThat(q->q.environment()==ChannelEnvironment.PRODUCTION));verifyNoInteractions(prices);
    }
    @Test void unknownSupplierOptionsIncompleteConfigurationAndMissingPricesHaveErrors() throws Exception {
        mvc.perform(get("/gygtest/1/suppliers/wrong/products")).andExpect(jsonPath("$.errorCode").value("INVALID_SUPPLIER"));verifyNoInteractions(discovery);
        for(var kind:List.of(FailureKind.NOT_FOUND,FailureKind.NOT_READY)){when(discovery.get(any())).thenReturn(Result.failure(new Failure(kind,"Unavailable",List.of())));for(var suffix:List.of("","/pricing-categories","/addons"))mvc.perform(get("/gygtest/1/products/missing"+suffix)).andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT")).andExpect(jsonPath("$.data").doesNotExist());}
        when(discovery.get(any())).thenReturn(Result.success(view(false)));when(prices.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.PRICE_UNAVAILABLE,"Refresh prices",List.of())));mvc.perform(get("/gygtest/1/products/gyg-saved/pricing-categories")).andExpect(jsonPath("$.errorCode").value("INTERNAL_SYSTEM_FAILURE"));
    }
}
