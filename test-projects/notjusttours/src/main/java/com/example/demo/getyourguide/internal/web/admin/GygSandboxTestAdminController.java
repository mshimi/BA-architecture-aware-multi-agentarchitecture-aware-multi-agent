package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.QueryAvailabilityUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.GygProductRepository;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSandboxTestSender;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.web.ApiProblem;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

/** Preview first; the send re-reads availability and refuses a changed request. No inventory writes. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/sandbox-tests")
public class GygSandboxTestAdminController {
    private final GygProductRepository products;
    private final QueryAvailabilityUseCase availability;
    private final GygSandboxTestSender sender;
    private final ObjectMapper json;
    private final Clock clock;

    public GygSandboxTestAdminController(GygProductRepository products, QueryAvailabilityUseCase availability,
            GygSandboxTestSender sender, ObjectMapper json, Clock clock) {
        this.products = products; this.availability = availability; this.sender = sender; this.json = json; this.clock = clock;
    }

    @PostMapping("/preview")
    public ResponseEntity<?> preview(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @PathVariable UUID optionId, @RequestBody Request request, JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment, "sandbox-preview", auth);
        return noStore(GygDraftEditAdminController.response(prepare(environment, productId, optionId, request).map(Prepared::preview)));
    }

    @PostMapping("/send")
    public ResponseEntity<?> send(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @PathVariable UUID optionId, @RequestBody Request request, JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment, "sandbox-send", auth);
        if (request.fingerprint() == null || request.fingerprint().isBlank())
            return noStore(ApiProblem.response(HttpStatus.BAD_REQUEST, "PREVIEW_REQUIRED", "Preview the request before sending it."));
        return noStore(prepare(environment, productId, optionId, request).fold(prepared -> {
            if (!prepared.preview().fingerprint().equals(request.fingerprint()))
                return ApiProblem.response(HttpStatus.CONFLICT, "PREVIEW_CHANGED", "Availability or prices changed. Load and review a new preview.");
            try {
                sender.send(prepared.supplierId(), prepared.slots());
                return ResponseEntity.accepted().body(new Accepted(202, clock.instant(), prepared.preview()));
            } catch (GygClientException failure) {
                // Do not expose upstream bodies or transport details (they may contain credentials).
                String message = switch (failure.status()) {
                    case 400 -> "GYG rejected the request (HTTP 400). Check the test details in the integration portal.";
                    case 401, 403 -> "GYG rejected the outbound credentials. Check the backend GYG credentials.";
                    case 429 -> "GYG's rate limit was reached. Wait before sending another test.";
                    default -> "The sandbox request was not confirmed as accepted. Check the portal before retrying.";
                };
                return ApiProblem.response(HttpStatus.BAD_GATEWAY, "GYG_SANDBOX_NOT_ACCEPTED", message);
            }
        }, failure -> GygDraftEditAdminController.response(Result.failure(failure))));
    }

    private Result<Prepared, Failure> prepare(ChannelEnvironment environment, UUID productId, UUID optionId, Request request) {
        var today = LocalDate.now(clock);
        if (request.date() == null || request.withPrices() == null || request.date().isBefore(today.minusDays(1))
                || request.date().isAfter(today.plusDays(365)))
            return fail(FailureKind.INVALID_INPUT, "Choose a departure date within the next year and a test type.");
        var owner = products.findById(environment, productId);
        if (owner.isEmpty()) return fail(FailureKind.NOT_FOUND, "Product not found in this environment.");
        var option = owner.get().snapshot().options().stream().filter(o -> o.id().equals(optionId)).findFirst();
        if (option.isEmpty()) return fail(FailureKind.NOT_FOUND, "Option does not belong to this product.");
        var supplierId = option.get().supplierProductId();
        var from = request.date().minusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        return availability.execute(new QueryAvailabilityUseCase.Query(environment, supplierId, from, from.plusDays(3)))
                .flatMap(response -> {
            var selected = response.occurrences().stream().filter(o -> o.departure().date().equals(request.date()))
                    .filter(o -> OffsetDateTime.of(o.departure().date(), o.departure().startTime(), o.departure().offset()).toInstant().isAfter(clock.instant()))
                    .sorted(Comparator.comparing(o -> o.departure().startTime())).toList();
            if (selected.isEmpty()) return fail(FailureKind.INVALID_STATE, "No prepared future departures found. Prepare this date in Seats & availability first.");
            if (selected.stream().anyMatch(o -> o.vacancies().isEmpty() || !o.issues().isEmpty()
                    || request.withPrices() && (o.retailPrices().isEmpty()
                    || o.retailPrices().stream().anyMatch(p -> p.participantTier() != null)
                    || o.retailPrices().stream().map(p -> p.unitPrice().currency()).distinct().count() != 1)))
                return fail(FailureKind.INVALID_STATE, "This departure does not have complete availability and supported category prices. Refresh its prepared data first.");
            var slots = selected.stream().map(o -> {
                var departure = OffsetDateTime.of(o.departure().date(), o.departure().startTime(), o.departure().offset());
                if (!request.withPrices()) return new SlotVacancies(departure, o.vacancies().orElseThrow());
                var prices = o.retailPrices().stream().sorted(Comparator.comparing(p -> p.category().name()))
                        .map(p -> new RetailPrice(p.category().name(), p.unitPrice().amount()
                                .movePointRight(p.unitPrice().currency().fractionDigits()).longValueExact())).toList();
                return new SlotVacancies(departure, o.vacancies().orElseThrow(), List.of(), o.cutoff().orElse(Duration.ZERO).toSeconds(),
                        o.retailPrices().getFirst().unitPrice().currency().name(), prices);
            }).toList();
            var payload = GygSandboxTestSender.payload(supplierId.value(), slots);
            var fingerprint = fingerprint(environment + ":" + productId + ":" + optionId + ":" + request.withPrices(), payload);
            return Result.success(new Prepared(supplierId.value(), slots, new Preview(GygSandboxTestSender.ENDPOINT, payload, fingerprint)));
        });
    }

    private String fingerprint(String scope, Map<String, ?> payload) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(scope.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest(json.writeValueAsBytes(payload)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("Cannot prepare sandbox request", failure);
        }
    }
    private static Result<Prepared, Failure> fail(FailureKind kind, String message) {
        return Result.failure(new Failure(kind, message, List.of()));
    }
    private static ResponseEntity<?> noStore(ResponseEntity<?> response) {
        return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders()).header("Cache-Control", "no-store").body(response.getBody());
    }
    public record Request(LocalDate date, Boolean withPrices, String fingerprint) {}
    public record Preview(String endpoint, Map<String, ?> payload, String fingerprint) {}
    public record Accepted(int upstreamStatus, Instant acceptedAt, Preview request) {}
    private record Prepared(String supplierId, List<SlotVacancies> slots, Preview preview) {}
}
