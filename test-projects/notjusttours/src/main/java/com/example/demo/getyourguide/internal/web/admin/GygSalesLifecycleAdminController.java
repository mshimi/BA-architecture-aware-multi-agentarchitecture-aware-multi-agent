package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.DisableOrArchiveSalesUseCase;
import com.example.demo.getyourguide.internal.application.usecases.DisableOrArchiveSalesUseCase.Operation;
import com.example.demo.getyourguide.internal.application.usecases.EnableLocalSalesUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

/**
 * Local sales lifecycle (A06–A11): enable, disable and archive a product or one of its options.
 * Enabling answers the updated product with its effective eligibility; disabling and archiving need a reason.
 * Nothing here publishes, activates or deactivates anything on GetYourGuide.
 */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}")
public class GygSalesLifecycleAdminController {
    private final EnableLocalSalesUseCase enable;
    private final DisableOrArchiveSalesUseCase lifecycle;

    public GygSalesLifecycleAdminController(EnableLocalSalesUseCase enable, DisableOrArchiveSalesUseCase lifecycle) {
        this.enable = enable; this.lifecycle = lifecycle;
    }

    @PostMapping("/enable")
    public ResponseEntity<?> enableProduct(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Version request, JwtAuthenticationToken auth) {
        return GygDraftEditAdminController.response(enable.execute(new EnableLocalSalesUseCase.Command(
                GygDraftEditAdminController.context(environment, key, auth), new ProductTarget(productId), version(request.expectedVersion()))));
    }

    @PostMapping("/disable")
    public ResponseEntity<?> disableProduct(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Reasoned request, JwtAuthenticationToken auth) {
        return change(environment, key, auth, new ProductTarget(productId), request, Operation.DISABLE);
    }

    @PostMapping("/archive")
    public ResponseEntity<?> archiveProduct(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Reasoned request, JwtAuthenticationToken auth) {
        return change(environment, key, auth, new ProductTarget(productId), request, Operation.ARCHIVE);
    }

    @PostMapping("/options/{optionId}/enable")
    public ResponseEntity<?> enableOption(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Version request, JwtAuthenticationToken auth) {
        return GygDraftEditAdminController.response(enable.execute(new EnableLocalSalesUseCase.Command(
                GygDraftEditAdminController.context(environment, key, auth), new OptionTarget(productId, optionId), version(request.expectedVersion()))));
    }

    @PostMapping("/options/{optionId}/disable")
    public ResponseEntity<?> disableOption(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Reasoned request, JwtAuthenticationToken auth) {
        return change(environment, key, auth, new OptionTarget(productId, optionId), request, Operation.DISABLE);
    }

    @PostMapping("/options/{optionId}/archive")
    public ResponseEntity<?> archiveOption(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Reasoned request, JwtAuthenticationToken auth) {
        return change(environment, key, auth, new OptionTarget(productId, optionId), request, Operation.ARCHIVE);
    }

    private ResponseEntity<?> change(ChannelEnvironment environment, String key, JwtAuthenticationToken auth,
                                     SalesTarget target, Reasoned request, Operation operation) {
        return GygDraftEditAdminController.response(lifecycle.execute(new DisableOrArchiveSalesUseCase.Command(
                GygDraftEditAdminController.context(environment, key, auth), target, version(request.expectedVersion()), operation, request.reason())));
    }

    /** A missing version reaches the handler as -1 and is answered as INVALID_INPUT, like the draft edits. */
    private static long version(Long value) { return value == null ? -1 : value; }

    public record Version(Long expectedVersion) {}
    public record Reasoned(Long expectedVersion, String reason) {}
}
