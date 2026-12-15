package com.example.demo.iam.internal.web;

import com.example.demo.iam.internal.application.cleanup.CleanupSearchPreview;
import com.example.demo.iam.internal.application.cleanup.CleanupSearchPreview.SearchPreview;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Requires ROLE_ADMIN and DELETE_UNVERIFIED_CUSTOMERS through AdminApiRules. */
@RestController
@RequestMapping("/api/admin/customers/cleanup")
class CustomerCleanupAdminController {

    private final CleanupSearchPreview preview;

    CustomerCleanupAdminController(CleanupSearchPreview preview) {
        this.preview = preview;
    }

    @GetMapping
    ResponseEntity<SearchPreview> search(
            @RequestParam(defaultValue = "168") int createdWithinHours,
            @RequestParam(defaultValue = "24") int minimumAgeHours,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant asOf,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        SearchPreview result = preview.search(
                createdWithinHours, minimumAgeHours, asOf, page, size);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }
}
