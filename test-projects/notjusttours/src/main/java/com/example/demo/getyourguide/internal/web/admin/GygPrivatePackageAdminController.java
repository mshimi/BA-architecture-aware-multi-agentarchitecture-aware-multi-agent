package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.inventory.PrivateResourceCapacity;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/private-package")
public class GygPrivatePackageAdminController {
    private final PrivatePackageAdminUseCase handler;
    public GygPrivatePackageAdminController(PrivatePackageAdminUseCase handler) { this.handler=handler; }
    @PostMapping
    public Object configure(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,
        @RequestHeader("Idempotency-Key") String key,@RequestBody Configure input,JwtAuthenticationToken auth) {
        return handler.configure(new PrivatePackageAdminUseCase.Configure(GygDraftEditAdminController.context(environment,key,auth),productId,optionId,input.expectedVersion(),input.maximumParticipants(),input.copy(),input.title()));
    }
    @PostMapping("/prepare-sandbox")
    public Object prepare(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,
        @RequestHeader("Idempotency-Key") String key,@RequestBody Prepare input,JwtAuthenticationToken auth) {
        return handler.prepare(new PrivatePackageAdminUseCase.Prepare(GygDraftEditAdminController.context(environment,key,auth),productId,optionId,input.expectedVersion(),input.date(),input.startTimes(),input.simulatedResources()));
    }
    @ExceptionHandler({IllegalArgumentException.class,IllegalStateException.class,NoSuchElementException.class})
    ResponseEntity<?> invalid(RuntimeException e) { return ResponseEntity.unprocessableContent().body(Map.of("message",Objects.toString(e.getMessage(),"Private package unavailable"))); }
    @ExceptionHandler(GygRepositoryConflictException.class)
    ResponseEntity<?> conflict(RuntimeException e) { return ResponseEntity.status(409).body(Map.of("message",e.getMessage())); }
    public record Configure(long expectedVersion,int maximumParticipants,boolean copy,Translated<String> title) {}
    public record Prepare(long expectedVersion,LocalDate date,List<LocalTime> startTimes,int simulatedResources) {}
    @PostMapping("/prepare")
    public Object prepareManaged(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,
        @RequestHeader("Idempotency-Key") String key,@RequestBody PrepareManaged input,JwtAuthenticationToken auth) {
        if(input.expectedInventoryVersion()==null || input.capacity()==null) throw new IllegalArgumentException("Inventory version and resource capacity are required");
        return handler.prepareManaged(new PrivatePackageAdminUseCase.PrepareManaged(GygDraftEditAdminController.context(environment,key,auth),
            productId,optionId,input.expectedVersion(),input.expectedInventoryVersion(),input.date(),input.startTimes(),input.capacity()));
    }
    public record PrepareManaged(long expectedVersion,Long expectedInventoryVersion,LocalDate date,List<LocalTime> startTimes,PrivateResourceCapacity capacity) {}
}
