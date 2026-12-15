package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.offer.LaunchOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.ReplaceOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.WithdrawOfferUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.LaunchOfferRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for an excursion's offers ({@code /api/admin/excursions/{id}/commercials/offers}; ROLE_ADMIN): POST
 * to launch an offer (built in the excursion's currency), DELETE to withdraw one by id. Domain failures are mapped
 * by {@code CommercialsExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials/offers")
class OfferAdminController {

    private final LaunchOfferUseCase launchOffer;
    private final WithdrawOfferUseCase withdrawOffer;
    private final ReplaceOfferUseCase replaceOffer;

    OfferAdminController(LaunchOfferUseCase launchOffer, WithdrawOfferUseCase withdrawOffer,
            ReplaceOfferUseCase replaceOffer) {
        this.launchOffer = launchOffer;
        this.withdrawOffer = withdrawOffer;
        this.replaceOffer = replaceOffer;
    }

    @PostMapping
    ResponseEntity<OfferCreatedResponse> launch(@PathVariable UUID id, @Valid @RequestBody LaunchOfferRequest request) {
        UUID offerId = CommercialsEdits.orThrow(launchOffer.execute(
                new LaunchOfferUseCase.Command(id, CommercialsEdits.toOfferInput(request))));
        return ResponseEntity.status(HttpStatus.CREATED).body(new OfferCreatedResponse(offerId.toString()));
    }

    /** The UI's "edit": withdraws the target and launches the corrected offer in one transaction (immutable rows). */
    @PutMapping("/{offerId}")
    ResponseEntity<OfferCreatedResponse> replace(@PathVariable UUID id, @PathVariable UUID offerId,
            @Valid @RequestBody LaunchOfferRequest request) {
        UUID newOfferId = CommercialsEdits.orThrow(replaceOffer.execute(
                new ReplaceOfferUseCase.Command(id, offerId, CommercialsEdits.toOfferInput(request))));
        return ResponseEntity.ok(new OfferCreatedResponse(newOfferId.toString()));
    }

    @DeleteMapping("/{offerId}")
    ResponseEntity<Void> withdraw(@PathVariable UUID id, @PathVariable UUID offerId) {
        return CommercialsEdits.noContent(withdrawOffer.execute(new WithdrawOfferUseCase.Command(id, offerId)));
    }

    /** Success body: the id of the newly launched offer. */
    record OfferCreatedResponse(String offerId) {
    }
}
