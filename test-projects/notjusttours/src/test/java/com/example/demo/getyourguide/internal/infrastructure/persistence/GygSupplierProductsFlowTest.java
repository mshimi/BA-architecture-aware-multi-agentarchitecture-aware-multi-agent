package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.language.Language;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;
/** Real option index/snapshots and dated price repositories in disposable PostgreSQL. */
class GygSupplierProductsFlowTest {
    SavedReservationFlowTest f;DiscoverSavedSupplierProducts discovery;QuerySupplierReferencePrices prices;
    @BeforeAll static void database(){SavedReservationFlowTest.database();}
    @AfterAll static void close(){SavedReservationFlowTest.close();}
    @BeforeEach void setup(){
        f=new SavedReservationFlowTest();f.setup();f.tx.executeWithoutResult(s->{var p=f.products.findById(ENV,f.product.snapshot().id()).orElseThrow();p.editContent(new ProductContent(new Translated<>(Map.of(Language.ENGLISH,"Saved Cairo")),null,List.of()),f.actor,NOW);f.product=f.products.save(p);});
        discovery=new DiscoverSavedSupplierProducts(f.products,new JdbcSupplierOptionCandidates(ds));
        prices=new QuerySupplierReferencePrices(discovery,f.products,f.prices,new JdbcPreparedPrivateDepartures(new JdbcAggregateStore(ds)),f.settings,f.clock);
    }
    DiscoverSupplierProductsUseCase.GetQuery get(int n){return new DiscoverSupplierProductsUseCase.GetQuery(ENV,f.options.get(n).supplierProductId());}
    QuerySupplierReferencePricesUseCase.Query quote(){return new QuerySupplierReferencePricesUseCase.Query(ENV,f.options.getFirst().supplierProductId());}
    @Test void allPagesContainOptionIdsInStableOrderAndDoNotReturnParentIds(){
        var ids=new ArrayList<String>();Optional<String> cursor=Optional.empty();int pages=0;
        do{var page=discovery.list(new DiscoverSupplierProductsUseCase.ListQuery(ENV,new PageRequest(1,cursor))).getSuccess().orElseThrow();page.items().forEach(v->ids.add(v.option().supplierProductId().value()));cursor=page.nextCursor();assertThat(++pages).isLessThan(100);}while(cursor.isPresent());
        assertThat(ids).contains(f.options.get(0).supplierProductId().value(),f.options.get(1).supplierProductId().value()).doesNotContain(f.product.snapshot().id().toString()).doesNotHaveDuplicates().isSorted();
        var v=discovery.get(get(0)).getSuccess().orElseThrow();assertThat(DiscoverSavedSupplierProducts.title(v.productContent(),v.option().title())).isEqualTo("Saved Cairo");
    }
    @Test void invalidAndCrossEnvironmentIdentityOrCursorAreRejected(){
        assertThat(discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(ChannelEnvironment.PRODUCTION,get(0).supplierProductId())).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(ENV,new SupplierProductId(f.product.snapshot().id().toString()))).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        var page=discovery.list(new DiscoverSupplierProductsUseCase.ListQuery(ENV,new PageRequest(1,Optional.empty()))).getSuccess().orElseThrow();
        assertThat(discovery.list(new DiscoverSupplierProductsUseCase.ListQuery(ChannelEnvironment.PRODUCTION,new PageRequest(1,page.nextCursor()))).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
    }
    void setState(ProductState parent,OptionState child,boolean incomplete){f.tx.executeWithoutResult(t->{var p=f.products.findById(ENV,f.product.snapshot().id()).orElseThrow();var s=p.snapshot();var options=s.options().stream().map(o->new GygOption.State(o.id(),o.supplierProductId(),o.title(),o.description(),child,o.configurationRevision(),o.mapping(),incomplete?null:o.configuration(),o.remoteOption(),o.remoteConnectionState())).toList();f.products.save(GygProduct.restore(new GygProduct.State(s.id(),s.environment(),s.content(),parent,s.remoteActivity(),options,s.audit(),s.transitions()),p.version()));});}
    @Test void disabledArchivedAndIncompleteOptionsAreNotDiscoverable(){
        for(var state:List.of(OptionState.DISABLED,OptionState.ARCHIVED)){setState(ProductState.DRAFT,state,false);assertThat(discovery.get(get(0)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_READY);}
        setState(ProductState.DISABLED,OptionState.ENABLED,false);assertThat(discovery.get(get(0)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_READY);
        setState(ProductState.DRAFT,OptionState.DRAFT,true);assertThat(discovery.get(get(0)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.NOT_READY);
    }
    @Test void referencePricesUseEarliestFreshDepartureWithoutCombiningSeasons(){
        f.tx.executeWithoutResult(s->{for(var time:List.of(AM,PM)){var old=f.prices.find(ENV,get(0).supplierProductId(),NOW,NOW.plus(Duration.ofDays(100))).stream().filter(x->x.departure().startTime().equals(time)).findFirst().orElseThrow();f.prices.save(new PreparedOptionDeparture(ENV,old.supplierProductId(),old.optionRevision(),old.configurationVersion(),old.departure(),List.of(new CategoryRetailPrice(TicketCategory.ADULT,money(time.equals(AM)?"79":"90"),null),new CategoryRetailPrice(TicketCategory.CHILD,money(time.equals(AM)?"39":"45"),null)),old.preparedAt(),old.validUntil(),null));}});
        var response=prices.execute(quote()).getSuccess().orElseThrow();assertThat(response.stream().map(p->p.unitPrice().amount().intValue()).toList()).containsExactly(79,39);
        assertThat(discovery.get(get(0)).getSuccess()).isPresent();
    }
    @Test void staleOrRevisionMismatchedPricesFailWithoutHidingSavedDetails(){
        f.clock.now=NOW.plus(Duration.ofDays(5));assertThat(prices.execute(quote()).getSuccess().orElseThrow()).isEmpty();assertThat(discovery.get(get(0)).getSuccess()).isPresent();
        f.clock.now=NOW;f.settings.save(new com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration(ENV,1,new java.math.BigDecimal("35"),24,f.actor,NOW),0);
        assertThat(prices.execute(quote()).getSuccess().orElseThrow()).isEmpty();
    }
    @Test void pausedPoolDoesNotHideOnboardingConfiguration(){
        f.tx.executeWithoutResult(s->{var p=f.pools.find(ENV,f.pool.snapshot().id()).orElseThrow();p.configure("Paused",p.snapshot().limit(),true,f.actor,NOW);f.pools.save(p);});
        assertThat(discovery.get(get(0)).getSuccess()).isPresent();assertThat(prices.execute(quote()).getSuccess()).isPresent();
    }
}
