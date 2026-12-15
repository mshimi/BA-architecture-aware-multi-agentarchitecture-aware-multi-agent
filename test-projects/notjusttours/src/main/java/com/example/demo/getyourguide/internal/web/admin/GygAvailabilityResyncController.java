package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.GygProductRepository;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.ResponseEntity;
/** Explicit re-advertisement after linking an option in the supplier portal. It queues durable work. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/availability/resync")
public class GygAvailabilityResyncController {
    private final GygProductRepository products;private final InventoryChanges changes;private final InventoryCommandJournal journal;
    public GygAvailabilityResyncController(GygProductRepository products,InventoryChanges changes,InventoryCommandJournal journal){this.products=products;this.changes=changes;this.journal=journal;}
    @PostMapping @Transactional
    public Report resync(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@RequestHeader("Idempotency-Key")String key,JwtAuthenticationToken auth){
        GygDraftEditAdminController.context(environment,key,auth);
        return journal.execute(environment,key,Map.of("operation","RESYNC_AVAILABILITY","product",productId),Report.class,()->{
            var product=products.findById(environment,productId).orElseThrow();
            var pools=product.snapshot().options().stream().filter(o->o.configuration()!=null&&o.configuration().inventory()!=null).map(o->o.configuration().inventory().poolId()).distinct().toList();
            pools.forEach(pool->changes.record(environment,pool,null));return new Report(pools.size());
        });
    }
    public record Report(int queuedPools){}
    @ExceptionHandler(NoSuchElementException.class)ResponseEntity<?> missing(){return ResponseEntity.notFound().build();}
}
