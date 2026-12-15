package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.web.ApiProblem;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** AdminApiRules requires VIEW_AUDIT_LOG for these reads; cleanup has a separate controller and permission. */
@RestController
@RequestMapping("/api/admin/audit/gyg")
class GygAuditAdminController {
    private final GygAuditQueries queries;

    GygAuditAdminController(GygAuditQueries queries) { this.queries = queries; }

    @GetMapping
    ResponseEntity<?> list(@RequestParam(required = false) ChannelEnvironment environment,
            @RequestParam(required = false) GygAuditQueries.Outcome outcome,
            @RequestParam(required = false) String endpoint, @RequestParam(required = false) String productId,
            @RequestParam(required = false) String reference,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate till,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        try {
            var result = queries.list(new GygAuditQueries.Search(environment, outcome, endpoint, productId, reference, from, till, page, size));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException invalid) {
            return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", invalid.getMessage());
        }
    }

    @GetMapping("/{id}")
    ResponseEntity<?> detail(@PathVariable UUID id) {
        var result = queries.find(id);
        if (result.isEmpty()) return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", "GYG audit entry not found");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.get());
    }
}
