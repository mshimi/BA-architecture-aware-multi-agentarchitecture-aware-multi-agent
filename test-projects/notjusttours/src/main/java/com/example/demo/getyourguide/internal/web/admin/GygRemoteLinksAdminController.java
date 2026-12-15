package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.RecordRemoteLinksUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}")
public class GygRemoteLinksAdminController {
    private final RecordRemoteLinksUseCase links;

    public GygRemoteLinksAdminController(RecordRemoteLinksUseCase links) { this.links = links; }

    @PostMapping("/remote-links")
    public ResponseEntity<?> record(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Request request, JwtAuthenticationToken auth) {
        var context = GygDraftEditAdminController.context(environment, key, auth);
        try {
            var options = request.options() == null ? List.<RecordRemoteLinksUseCase.OptionLinkInput>of()
                    : request.options().stream().map(o -> o == null ? null : new RecordRemoteLinksUseCase.OptionLinkInput(
                            o.optionId(), o.remoteOptionId() == null ? 0 : o.remoteOptionId().longValueExact())).toList();
            return GygDraftEditAdminController.response(links.execute(new RecordRemoteLinksUseCase.Command(context, productId,
                    request.expectedVersion() == null ? -1 : request.expectedVersion(),
                    Optional.ofNullable(request.remoteActivityId()).map(BigDecimal::longValueExact), options)));
        } catch (ArithmeticException invalid) {
            return GygDraftEditAdminController.response(Result.failure(new Failure(FailureKind.INVALID_INPUT,
                    "GetYourGuide IDs must be whole numbers within the supported integer range", List.of())));
        }
    }

    // Exact conversion prevents JSON decimals from silently targeting a different numeric ID.
    public record Request(Long expectedVersion, BigDecimal remoteActivityId, List<OptionReference> options) {}
    public record OptionReference(UUID optionId, BigDecimal remoteOptionId) {}
}
