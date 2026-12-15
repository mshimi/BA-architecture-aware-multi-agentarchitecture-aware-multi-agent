package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.application.ports.SupplierOptionCandidates;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** UC-10. Discover configured option identities without requiring a remote connection or available seats. */
@Service
@Transactional(readOnly=true)
public class DiscoverSavedSupplierProducts implements DiscoverSupplierProductsUseCase {
    private final GygProductRepository products;private final SupplierOptionCandidates candidates;
    public DiscoverSavedSupplierProducts(GygProductRepository products,SupplierOptionCandidates candidates){this.products=products;this.candidates=candidates;}
    private static <T> Result<T,Failure> fail(FailureKind kind,String message){return Result.failure(new Failure(kind,message,List.of()));}
    public Result<Page<SupplierOptionView>,Failure> list(ListQuery q){
        if(q==null||q.environment()==null||q.page()==null||q.page().limit()<1||q.page().limit()>1000)return fail(FailureKind.INVALID_INPUT,"Environment and page size 1-1000 required");
        String after="";
        if(q.page().cursor()!=null && q.page().cursor().isPresent())try{
            var cursor=new String(Base64.getUrlDecoder().decode(q.page().cursor().get()),StandardCharsets.UTF_8);
            String prefix=q.environment().name()+":";if(!cursor.startsWith(prefix)||cursor.length()>400)throw new IllegalArgumentException();after=cursor.substring(prefix.length());
        }catch(IllegalArgumentException ex){return fail(FailureKind.INVALID_INPUT,"Invalid discovery cursor for this environment");}
        List<SupplierOptionView> result=new ArrayList<>();String last=after;
        while(result.size()<q.page().limit()){
            var batch=candidates.after(q.environment(),last,Math.min(1000,q.page().limit()-result.size()));
            if(batch.isEmpty())return Result.success(new Page<>(List.copyOf(result),Optional.empty()));
            for(var candidate:batch){last=candidate.option().supplierProductId().value();if(eligible(candidate.product(),candidate.option()))result.add(view(candidate.product(),candidate.option()));}
        }
        var cursor=Base64.getUrlEncoder().withoutPadding().encodeToString((q.environment().name()+":"+last).getBytes(StandardCharsets.UTF_8));
        return Result.success(new Page<>(List.copyOf(result),Optional.of(cursor)));
    }
    public Result<SupplierOptionView,Failure> get(GetQuery q){
        if(q==null||q.environment()==null||q.supplierProductId()==null||q.supplierProductId().value()==null||q.supplierProductId().value().isBlank()||q.supplierProductId().value().length()>255)return fail(FailureKind.INVALID_INPUT,"Option supplier ID required");
        var found=products.findBySupplierProductId(q.environment(),q.supplierProductId());
        if(found.isEmpty())return fail(FailureKind.NOT_FOUND,"Unknown option in this environment");
        var p=found.get().snapshot();var o=p.options().stream().filter(x->x.supplierProductId().equals(q.supplierProductId())).findFirst().orElseThrow();
        if(!eligible(p,o))return fail(FailureKind.NOT_READY,"Option is not configured for supplier discovery");
        return Result.success(view(p,o));
    }
    /** Lifecycle intent plus discovery-grade readiness; both come from the shared rule so enable and discovery agree. */
    private static boolean eligible(GygProduct.State p,GygOption.State o){
        return SalesReadiness.lifecycle(p.environment(),p.state(),o.state()) && SalesReadiness.option(p.environment(),p,o).ready();
    }
    private static SupplierOptionView view(GygProduct.State p,GygOption.State o){return new SupplierOptionView(p.id(),p.content(),new OptionView(o.id(),o.supplierProductId(),o.title(),o.description(),o.state(),o.configurationRevision(),o.mapping(),Optional.ofNullable(o.configuration()),Optional.ofNullable(o.remoteOption()),o.remoteConnectionState()));}
    /** Prefer English, then a deterministic nonblank saved translation; never invent product wording. */
    public static String text(Translated<String> translated){
        if(translated==null)return "";
        Map<?,String> values=translated.raw();
        return values.entrySet().stream().filter(e->!e.getValue().isBlank()).sorted(Comparator.comparing(e->language(e.getKey()).equals("ENGLISH")?"":language(e.getKey()))).map(Map.Entry::getValue).findFirst().orElse("");
    }
    private static String language(Object key){return key instanceof Enum<?> value?value.name():key.toString();}
    public static String title(ProductContent parent,Translated<String> option){var value=text(option);return value.isBlank()?text(parent.title()):value;}
}
