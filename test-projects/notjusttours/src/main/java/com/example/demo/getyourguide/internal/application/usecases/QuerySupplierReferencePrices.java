package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional(readOnly=true)
public class QuerySupplierReferencePrices implements QuerySupplierReferencePricesUseCase {
    private final DiscoverSupplierProductsUseCase discovery;private final GygProductRepository products;
    private final PreparedOptionDepartureRepository shared;private final PreparedPrivateDepartureRepository groups;
    private final GygConfigurationRepository settings;private final Clock clock;
    public QuerySupplierReferencePrices(DiscoverSupplierProductsUseCase discovery,GygProductRepository products,PreparedOptionDepartureRepository shared,PreparedPrivateDepartureRepository groups,GygConfigurationRepository settings,Clock clock){this.discovery=discovery;this.products=products;this.shared=shared;this.groups=groups;this.settings=settings;this.clock=clock;}
    private static <T> Result<T,Failure> fail(String message){return Result.failure(new Failure(FailureKind.PRICE_UNAVAILABLE,message,List.of()));}
    public Result<List<CategoryRetailPrice>,Failure> execute(Query q){
        if(q==null)return Result.failure(new Failure(FailureKind.INVALID_INPUT,"Query required",List.of()));
        return discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(q.environment(),q.supplierProductId())).flatMap(v->{
            var owner=products.findBySupplierProductId(q.environment(),q.supplierProductId()).orElseThrow().snapshot();
            var o=owner.options().stream().filter(x->x.supplierProductId().equals(q.supplierProductId())).findFirst().orElseThrow();
            var config=settings.find(q.environment());if(config.isEmpty())return Result.success(List.of());
            var now=clock.instant();var until=now.plus(Duration.ofDays(400));
            if(o.mapping().privatePackage()!=null){
                return groups.find(q.environment(),q.supplierProductId(),now,until).stream()
                    .filter(p->p.start().toInstant().isAfter(now)&&p.validUntil().isAfter(now)&&p.optionRevision()==o.configurationRevision()&&p.configurationVersion()==config.get().version()&&QueryOptionAvailability.allows(o,p.departure().date(),p.departure().startTime()))
                    .sorted(Comparator.comparing(p->p.start().toInstant())).findFirst()
                    .<Result<List<CategoryRetailPrice>,Failure>>map(p->Result.success(List.of(new CategoryRetailPrice(TicketCategory.GROUP,p.sellingPrice(),null))))
                    .orElseGet(()->Result.success(List.of()));
            }
            var expected=((TicketingPolicy.Individual)o.configuration().ticketing()).categories().stream().map(CategoryDefinition::category).collect(java.util.stream.Collectors.toSet());
            return shared.find(q.environment(),q.supplierProductId(),now,until).stream()
                .filter(p->p.start().isAfter(now)&&p.validUntil().isAfter(now)&&p.optionRevision()==o.configurationRevision()&&p.configurationVersion()==config.get().version()&&QueryOptionAvailability.allows(o,p.departure().date(),p.departure().startTime()))
                .filter(p->p.prices().size()==expected.size()&&p.prices().stream().map(CategoryRetailPrice::category).collect(java.util.stream.Collectors.toSet()).equals(expected)&&p.prices().stream().map(x->x.unitPrice().currency()).distinct().count()==1&&p.prices().stream().allMatch(x->x.participantTier()==null))
                .sorted(Comparator.comparing(PreparedOptionDeparture::start)).findFirst().<Result<List<CategoryRetailPrice>,Failure>>map(p->Result.success(p.prices()))
                .orElseGet(()->Result.success(List.of()));
        });
    }
}
