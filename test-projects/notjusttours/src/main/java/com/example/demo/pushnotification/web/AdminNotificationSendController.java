package com.example.demo.pushnotification.web;

import com.example.demo.pushnotification.application.RegisterCustomerNotificationUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin hand-send of the two curated notification kinds ({@code /api/admin/customer-notifications};
 * ROLE_ADMIN via the global admin rule): a {@code PROMOTION} (headline + optional promo code) and a
 * {@code GENERAL} notice (title + message), each to ONE named customer. Deliberately per-recipient, not a
 * broadcast — a "send to everyone" belongs to a campaign tool with consent filtering, scheduling and an
 * audit trail, and a loop over this endpoint would counterfeit one without any of those.
 *
 * <p>The other four notification kinds cannot be hand-sent: they assert facts (a reply arrived, a pickup
 * was set, a booking moved) and are produced only by the modules where those facts happen.
 */
@RestController
@RequestMapping("/api/admin/customer-notifications")
class AdminNotificationSendController {

    private final RegisterCustomerNotificationUseCase register;

    AdminNotificationSendController(RegisterCustomerNotificationUseCase register) {
        this.register = register;
    }

    @PostMapping("/promotion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void promotion(@Valid @RequestBody PromotionRequest request) {
        register.execute(new RegisterCustomerNotificationUseCase.Promotion(
                request.recipientId(), null, request.headline(), request.promoCode()));
    }

    @PostMapping("/general")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void general(@Valid @RequestBody GeneralRequest request) {
        register.execute(new RegisterCustomerNotificationUseCase.General(
                request.recipientId(), null, request.title(), request.message()));
    }

    record PromotionRequest(
            @NotNull UUID recipientId,
            @NotBlank @Size(max = 200) String headline,
            @Size(max = 64) String promoCode) {
    }

    record GeneralRequest(
            @NotNull UUID recipientId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 2000) String message) {
    }
}
