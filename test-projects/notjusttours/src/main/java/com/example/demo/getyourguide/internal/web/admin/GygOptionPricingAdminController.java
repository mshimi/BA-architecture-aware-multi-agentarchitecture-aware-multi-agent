package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.ConfigureOptionPricingUseCase;
import com.example.demo.getyourguide.internal.domain.product.GygProductRepository;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/pricing")
public class GygOptionPricingAdminController {
    private final ConfigureOptionPricingUseCase configure;
    private final GygProductRepository products;
    private final OptionPricingSourceGateway sources;
    public GygOptionPricingAdminController(ConfigureOptionPricingUseCase configure, GygProductRepository products, OptionPricingSourceGateway sources) {
        this.configure=configure;this.products=products;this.sources=sources;
    }
    @PostMapping
    public ResponseEntity<?> configure(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key,@RequestBody Request request,JwtAuthenticationToken auth) {
        return GygDraftEditAdminController.response(configure.execute(new ConfigureOptionPricingUseCase.Command(
                GygDraftEditAdminController.context(environment,key,auth),productId,optionId,request.expectedVersion()==null?-1:request.expectedVersion(),request.pricing())));
    }
    @GetMapping("/source")
    public ResponseEntity<OptionPricingSourceGateway.Source> source(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,
            @PathVariable UUID optionId,JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment,"pricing-source-read",auth);
        var product=products.findById(environment,productId).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Product not found"));
        var option=product.snapshot().options().stream().filter(child->child.id().equals(optionId)).findFirst()
                .orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Option not found"));
        if(option.mapping()==null) throw new ResponseStatusException(NOT_FOUND,"Source mapping not found");
        var source=sources.find(option.mapping().excursionId()).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Source excursion not found"));
        return ResponseEntity.ok().header("Cache-Control","no-store").body(source);
    }
    public record Request(Long expectedVersion,ConfigureOptionPricingUseCase.Input pricing) {}
}
