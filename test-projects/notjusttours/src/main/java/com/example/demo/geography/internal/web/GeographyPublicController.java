package com.example.demo.geography.internal.web;

import com.example.demo.geography.LocationType;
import com.example.demo.geography.PlaceLookupUseCase;
import com.example.demo.geography.PlaceSearch;
import com.example.demo.geography.PlaceView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public storefront API for the geography module ({@code /api/public/places}; unauthenticated — under the
 * {@code /api/public/**} permit-all rule; the POST carries the app-wide CSRF double-submit like every
 * other cookie-context write).
 *
 * <p>GEO REFACTOR: the search became the Google-backed lookup ({@link PlaceLookupUseCase}) — same URL,
 * same parameters, same response shape, plus suggested-but-not-yet-adopted rows carrying a {@code ref}
 * instead of an {@code id}. {@code POST /select} redeems such a ref and answers with a catalog row.
 * The caller cannot tell where a result came from, which is the point.
 */
@RestController
@RequestMapping("/api/public/places")
class GeographyPublicController {

    private final PlaceLookupUseCase placeLookup;

    GeographyPublicController(PlaceLookupUseCase placeLookup) {
        this.placeLookup = placeLookup;
    }

    /** Merged hotels (locations) + cities for the storefront place picker (capped at {@code limit}, max 50). */
    @GetMapping
    List<PlaceView> places(
            @RequestParam(value = "scope", required = false) PlaceSearch.Scope scope,
            @RequestParam(value = "locationTypes", required = false) Set<LocationType> locationTypes,
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "limit", defaultValue = "20") int limit,
            HttpServletRequest request) {
        return placeLookup.search(new PlaceSearch(
                scope == null ? PlaceSearch.Scope.BOTH : scope, locationTypes, query), limit, clientOf(request));
    }

    /**
     * Redeem a suggested place's {@code ref} — adopts it into the catalog (idempotent) and returns the
     * catalog row with a real {@code id}. 404 when the ref is unknown, expired, or unredeemable.
     */
    @PostMapping("/select")
    PlaceView select(@Valid @RequestBody SelectRequest request, HttpServletRequest http) {
        return placeLookup.select(new PlaceLookupUseCase.Select(request.ref(), request.name(), clientOf(http)));
    }

    record SelectRequest(
            @NotBlank @Size(max = 512) String ref,
            /** The suggestion text the client displayed — the name fallback if the server no longer remembers it. */
            @Size(max = 200) String name) {
    }

    /** First {@code X-Forwarded-For} hop else the socket address — same client key as the auth throttle. */
    private static String clientOf(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].strip();
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }
}
