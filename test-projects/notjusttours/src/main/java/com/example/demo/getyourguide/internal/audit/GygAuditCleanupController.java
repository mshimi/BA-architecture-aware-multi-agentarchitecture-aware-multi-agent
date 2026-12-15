package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.web.ApiProblem;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/audit/gyg/cleanup")
class GygAuditCleanupController {
    private final GygAuditCleanup cleanup;
    GygAuditCleanupController(GygAuditCleanup cleanup) { this.cleanup = cleanup; }
    record Request(ChannelEnvironment environment, LocalDate from, LocalDate till, Long expectedCount, boolean confirm) {
        GygAuditCleanup.Range range() { return new GygAuditCleanup.Range(environment, from, till); }
    }

    @PostMapping("/preview")
    ResponseEntity<?> preview(@RequestBody Request request) {
        try { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cleanup.preview(request.range())); }
        catch (IllegalArgumentException invalid) { return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", invalid.getMessage()); }
    }

    @DeleteMapping
    ResponseEntity<?> clear(@RequestBody Request request, JwtAuthenticationToken auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))
                || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("PERM_DELETE_GYG_AUDIT")))
            throw new AccessDeniedException("GYG audit deletion permission is required");
        try {
            if (!request.confirm() || request.expectedCount() == null)
                throw new IllegalArgumentException("Preview first, then supply expectedCount and confirm=true");
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cleanup.clear(request.range(),
                    request.expectedCount(), UUID.fromString(auth.getToken().getSubject())));
        } catch (GygAuditCleanup.Changed changed) {
            return ApiProblem.response(HttpStatus.CONFLICT, "AUDIT_RANGE_CHANGED", changed.getMessage());
        } catch (IllegalArgumentException invalid) {
            return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", invalid.getMessage());
        }
    }
}
