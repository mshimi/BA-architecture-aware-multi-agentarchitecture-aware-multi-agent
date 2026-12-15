package com.example.demo.security.internal.web;

import com.example.demo.iam.ChangeEmailUseCase;
import com.example.demo.security.CurrentAuthenticated;
import com.example.demo.security.UserRole;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserPassword;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets a signed-in user begin moving their sign-in address: {@code POST /api/account/change-email} —
 * {@link ChangePasswordController}'s sibling in every deliberate way. Authenticated (not under
 * {@code /api/auth/**}), CSRF-protected, the account taken from the session token, and the current
 * password re-entered: a live session is not proof enough to point the account at another mailbox.
 *
 * <p>204 means "the confirmation is on its way to the new address" — nothing about sign-in changes until
 * that mailbox clicks. A social account is refused with {@code 409 NOT_A_PASSWORD_ACCOUNT} (its address is
 * a contact detail; the customer profile owns that change), a wrong password with
 * {@code 401 INVALID_CREDENTIALS}, a taken address with {@code 409 EMAIL_ALREADY_REGISTERED} (the
 * registration endpoint's recorded W11 verdict: an honest conflict on a throttled endpoint), and the
 * per-address send cap answers {@code 429} — the caller is authenticated, so honesty leaks nothing, and a
 * silent swallow would leave them waiting for a mail that never comes.
 */
@RestController
class ChangeEmailController {

    private final ChangeEmailUseCase changeEmail;
    private final EmailSendRateLimit emailSends;

    ChangeEmailController(ChangeEmailUseCase changeEmail, EmailSendRateLimit emailSends) {
        this.changeEmail = changeEmail;
        this.emailSends = emailSends;
    }

    @PostMapping("/api/account/change-email")
    ResponseEntity<Object> changeEmail(@CurrentAuthenticated UserRole.AuthenticatedRole me,
                                       @RequestBody ChangeEmailRequest request) {
        Email newEmail = new Email(request.newEmail());
        if (!emailSends.tryAcquire(newEmail.value())) {
            // Keyed on the NEW address — this endpoint must not become a mail cannon aimed at a stranger's
            // inbox, however authenticated the hand on the trigger is.
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(ApiProblem.response(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                            "Too many attempts for this address — try again later.").getBody());
        }
        return changeEmail.execute(new ChangeEmailUseCase.Request(
                        me.id(), newEmail, new UserPassword(request.currentPassword())))
                .fold(ok -> ResponseEntity.noContent().<Object>build(), IamErrors::toResponse);
    }

    /** Where the account should move to, and the current password that authorises asking. */
    record ChangeEmailRequest(String newEmail, String currentPassword) {
    }
}
