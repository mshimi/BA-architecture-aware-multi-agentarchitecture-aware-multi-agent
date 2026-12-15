package com.example.demo.iam.internal.web;

import com.example.demo.iam.internal.application.cleanup.CleanupSelectionLifecycle;
import com.example.demo.iam.internal.application.cleanup.CleanupSelectionLifecycle.Review;
import com.example.demo.iam.internal.application.cleanup.ProcessCleanupBatch;
import com.example.demo.iam.internal.application.cleanup.ProcessCleanupBatch.BatchResult;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection.PreparedSelection;
import com.example.demo.iam.internal.application.cleanup.PrepareCleanupSelection.Request;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Selection;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/customers/cleanup/selections")
class CleanupSelectionAdminController {

    private final PrepareCleanupSelection selections;
    private final CleanupSelectionLifecycle lifecycle;
    private final ProcessCleanupBatch batches;

    CleanupSelectionAdminController(PrepareCleanupSelection selections,
                                    CleanupSelectionLifecycle lifecycle, ProcessCleanupBatch batches) {
        this.selections = selections;
        this.lifecycle = lifecycle;
        this.batches = batches;
    }

    @PostMapping
    ResponseEntity<PreparedSelection> prepare(
            @RequestBody Request request, @AuthenticationPrincipal Jwt admin) {
        if (admin == null) {
            throw new AccessDeniedException("An authenticated admin token is required.");
        }
        PreparedSelection result = selections.prepare(UUID.fromString(admin.getSubject()), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping("/{id}")
    ResponseEntity<Review> review(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt admin) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(lifecycle.review(actor(admin), id, page, size));
    }

    @PostMapping("/{id}/confirm")
    ResponseEntity<Selection> confirm(
            @PathVariable UUID id,
            @RequestBody ConfirmationRequest request,
            @AuthenticationPrincipal Jwt admin) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(lifecycle.confirm(actor(admin), id, request.confirmation()));
    }

    @PostMapping("/{id}/batch")
    ResponseEntity<BatchResult> batch(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "100") int limit,
            @AuthenticationPrincipal Jwt admin) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(batches.process(actor(admin), id, limit));
    }

    private static UUID actor(Jwt admin) {
        if (admin == null) {
            throw new AccessDeniedException("An authenticated admin token is required.");
        }
        return UUID.fromString(admin.getSubject());
    }

    record ConfirmationRequest(String confirmation) {}
}
