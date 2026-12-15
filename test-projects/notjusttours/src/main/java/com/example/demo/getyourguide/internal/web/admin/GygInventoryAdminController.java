package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.InventoryAdminUseCase;
import com.example.demo.getyourguide.internal.domain.inventory.GygSeatLimit;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Admin-only pool commands. Source capacity is never accepted from an admin request. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}")
public class GygInventoryAdminController {
    private final InventoryAdminUseCase inventory;
    private final com.example.demo.getyourguide.internal.application.usecases.PrepareSharedAvailability preparation;
    public GygInventoryAdminController(InventoryAdminUseCase inventory,com.example.demo.getyourguide.internal.application.usecases.PrepareSharedAvailability preparation) { this.inventory=inventory;this.preparation=preparation; }
    @GetMapping("/products/{productId}/inventory")
    public ResponseEntity<?> inspect(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@RequestParam LocalDate date,JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment,"read",auth);
        return ResponseEntity.ok().header("Cache-Control","no-store").body(inventory.inspect(environment,productId,date));
    }
    @PostMapping("/products/{productId}/inventory")
    public Object prepare(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@RequestHeader("Idempotency-Key") String key,
                         @RequestBody Prepare request,JwtAuthenticationToken auth) {
        return inventory.prepare(new InventoryAdminUseCase.Prepare(GygDraftEditAdminController.context(environment,key,auth),productId,
            request.expectedVersion(),request.excursionId(),request.optionIds(),request.label(),request.date()));
    }
    @PostMapping("/inventory/{poolId}/configure")
    public Object configure(@PathVariable ChannelEnvironment environment,@PathVariable UUID poolId,@RequestHeader("Idempotency-Key") String key,
                           @RequestBody Configure request,JwtAuthenticationToken auth) {
        return inventory.configure(new InventoryAdminUseCase.Configure(GygDraftEditAdminController.context(environment,key,auth),poolId,
            request.expectedVersion(),request.label(),request.limit(),request.paused(),request.date()));
    }
    @PostMapping("/inventory/{poolId}/override")
    public Object override(@PathVariable ChannelEnvironment environment,@PathVariable UUID poolId,@RequestHeader("Idempotency-Key") String key,
                          @RequestBody DayOverride request,JwtAuthenticationToken auth) {
        return inventory.override(new InventoryAdminUseCase.Override(GygDraftEditAdminController.context(environment,key,auth),poolId,request.date(),request.expectedVersion(),request.limit()));
    }
    @PostMapping("/inventory/{poolId}/refresh")
    public Object refresh(@PathVariable ChannelEnvironment environment,@PathVariable UUID poolId,@RequestHeader("Idempotency-Key") String key,
                         @RequestBody Refresh request,JwtAuthenticationToken auth) {
        var result=inventory.refresh(new InventoryAdminUseCase.Refresh(GygDraftEditAdminController.context(environment,key,auth),poolId,request.date()));
        preparation.prepare(environment,poolId,request.date());
        return result;
    }
    @ExceptionHandler({IllegalArgumentException.class,IllegalStateException.class,NoSuchElementException.class,GygRepositoryConflictException.class})
    public ResponseEntity<?> failure(RuntimeException ex) {
        int status=ex instanceof NoSuchElementException?404:ex instanceof GygRepositoryConflictException?409:422;
        return ResponseEntity.status(status).body(Map.of("message",Optional.ofNullable(ex.getMessage()).orElse("Inventory record not found")));
    }
    public record Prepare(long expectedVersion,UUID excursionId,List<UUID> optionIds,String label,LocalDate date) {
        public Prepare {
            if(expectedVersion<0 || excursionId==null || optionIds==null || label==null || date==null)
                throw new IllegalArgumentException("Version, source, options, name and date are required");
            optionIds=List.copyOf(optionIds);
        }
    }
    public record Configure(long expectedVersion,String label,GygSeatLimit limit,boolean paused,LocalDate date) {
        public Configure { if(expectedVersion<0 || label==null || limit==null || date==null) throw new IllegalArgumentException("Version, name, limit and date are required"); }
    }
    public record DayOverride(long expectedVersion,LocalDate date,GygSeatLimit limit) {
        public DayOverride { if(expectedVersion<0 || date==null) throw new IllegalArgumentException("Version and date are required"); }
    }
    public record Refresh(LocalDate date) {
        public Refresh { if(date==null) throw new IllegalArgumentException("Activity date is required"); }
    }
}
