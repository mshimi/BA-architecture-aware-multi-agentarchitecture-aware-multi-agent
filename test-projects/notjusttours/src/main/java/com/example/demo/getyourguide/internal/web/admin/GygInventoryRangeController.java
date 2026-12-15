package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.RefreshInventoryRangeUseCase;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/inventory/{poolId}/refresh-range")
public class GygInventoryRangeController {
    private final RefreshInventoryRangeUseCase handler;
    public GygInventoryRangeController(RefreshInventoryRangeUseCase handler){this.handler=handler;}
    @PostMapping
    public Object refresh(@PathVariable ChannelEnvironment environment,@PathVariable UUID poolId,
            @RequestHeader("Idempotency-Key")String key,@RequestBody Range request,JwtAuthenticationToken auth){
        return handler.execute(new RefreshInventoryRangeUseCase.Command(GygDraftEditAdminController.context(environment,key,auth),poolId,request.from(),request.to()));
    }
    public record Range(LocalDate from,LocalDate to){}
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException failure){return ResponseEntity.unprocessableEntity().body(Map.of("message",failure.getMessage()));}
}
