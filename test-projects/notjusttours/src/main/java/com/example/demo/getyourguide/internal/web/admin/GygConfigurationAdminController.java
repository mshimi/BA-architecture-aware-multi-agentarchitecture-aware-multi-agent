package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.GygConfigurationUseCase;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
/** Local module configuration only; does not modify the GYG commercial agreement. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/configuration")
public class GygConfigurationAdminController {
    private final GygConfigurationUseCase configuration;
    public GygConfigurationAdminController(GygConfigurationUseCase configuration) { this.configuration=configuration; }
    @GetMapping
    public ResponseEntity<?> inspect(@PathVariable ChannelEnvironment environment,JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment,"read",auth);
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Map.of("environment",environment,"configuration",configuration.inspect(environment)));
    }
    @PutMapping
    public Object save(@PathVariable ChannelEnvironment environment,@RequestBody Input input,JwtAuthenticationToken auth) {
        var context=GygDraftEditAdminController.context(environment,"configuration",auth);
        return configuration.configure(context,input.expectedVersion(),input.commissionPercentage(),input.minimumLeadHours());
    }
    @ExceptionHandler({IllegalArgumentException.class,GygRepositoryConflictException.class})
    public ResponseEntity<?> failure(RuntimeException e) { return ResponseEntity.status(e instanceof GygRepositoryConflictException?409:422).body(Map.of("message",e.getMessage())); }
    public record Input(Long expectedVersion,BigDecimal commissionPercentage,Integer minimumLeadHours) {
        public Input { if(expectedVersion==null || commissionPercentage==null || minimumLeadHours==null) throw new IllegalArgumentException("Version, commission and minimum lead hours are required"); }
    }
}
