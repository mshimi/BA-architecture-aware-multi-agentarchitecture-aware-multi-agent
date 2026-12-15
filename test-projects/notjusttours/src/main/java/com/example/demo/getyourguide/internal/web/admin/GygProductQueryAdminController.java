package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.queries.GygProductQueries;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

/** Authenticated admin access to local product summaries. This does not query GetYourGuide remotely. */
@RestController
@RequestMapping("/api/admin/getyourguide/products")
public class GygProductQueryAdminController {
    private final GygProductQueries queries;

    public GygProductQueryAdminController(GygProductQueries queries) { this.queries = queries; }

    @GetMapping("/{productId}")
    public ResponseEntity<?> detail(@PathVariable UUID productId, @RequestParam ChannelEnvironment environment,
            JwtAuthenticationToken authentication) {
        requireAdmin(authentication);
        var result = queries.find(environment, productId);
        if (result.isEmpty()) return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", "Product not found in this environment");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.get());
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) ChannelEnvironment environment,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken authentication) {
        requireAdmin(authentication);
        try {
            var result = queries.list(new GygProductQueries.Query(environment, page, size));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException invalid) {
            return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", invalid.getMessage());
        }
    }

    private static void requireAdmin(JwtAuthenticationToken authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getAuthorities().stream()
                .noneMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")))
            throw new AccessDeniedException("Administrator access is required");
    }
}
