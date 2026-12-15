package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.PreviewOptionPriceUseCase;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation.Quantity;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

/** POST is a read-only calculation with a structured sample party; no command journal or writes. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/pricing/preview")
public class GygOptionPricePreviewAdminController {
    private final PreviewOptionPriceUseCase preview;
    public GygOptionPricePreviewAdminController(PreviewOptionPriceUseCase preview){this.preview=preview;}
    @PostMapping
    public ResponseEntity<?> preview(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,
            @RequestBody Request request,JwtAuthenticationToken auth) {
        var result=GygDraftEditAdminController.response(preview.execute(new PreviewOptionPriceUseCase.Query(
                GygDraftEditAdminController.context(environment,"price-preview",auth),productId,optionId,
                request.expectedVersion()==null?-1:request.expectedVersion(),request.date(),request.time(),
                request.adults()==null?-1:request.adults(),request.childAges(),request.quantities())));
        return ResponseEntity.status(result.getStatusCode()).headers(result.getHeaders()).header("Cache-Control","no-store").body(result.getBody());
    }
    public record Request(Long expectedVersion,LocalDate date,LocalTime time,Integer adults,List<Integer> childAges,List<Quantity> quantities) {}
}
