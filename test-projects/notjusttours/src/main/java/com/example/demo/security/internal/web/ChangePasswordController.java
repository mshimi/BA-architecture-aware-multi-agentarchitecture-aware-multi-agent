package com.example.demo.security.internal.web;

import com.example.demo.iam.PasswordManagerUseCase;
import com.example.demo.security.CurrentAuthenticated;
import com.example.demo.security.UserRole;
import com.example.demo.shared.inputs.UserPassword;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets a signed-in user change their own password: {@code POST /api/account/change-password}.
 *
 * <p><strong>Authenticated, not public.</strong> The path is deliberately <em>not</em> under
 * {@code /api/auth/**} (which the security module permits without a token) — it falls through to the API
 * chain's {@code anyRequest().authenticated()} fallback, so a tokenless call is a 401 before it ever reaches
 * this method. Being a cookie-authenticated mutation, it also carries the CSRF double-submit header like every
 * other write (it is not on the auth CSRF-exemption list).
 *
 * <p>The account is taken from the session token ({@link CurrentAuthenticated#id()}), never from the body —
 * there is no field that could aim this at another account. Only an <strong>email + password</strong> account
 * has a password to change: a social sign-in (Google / Apple / Facebook) is refused with {@code 409}
 * {@code NOT_A_PASSWORD_ACCOUNT}, a wrong current password with {@code 401} {@code INVALID_CREDENTIALS}, and a
 * new password that fails the {@link UserPassword} policy with {@code 400} (via the global error advice).
 *
 * <p>Lives in {@code security} — like {@link AuthController} — because it joins the current principal
 * ({@code security}) to the {@code iam} use case; {@code security} already depends on {@code iam}, so this is
 * the natural home without a module cycle.
 */
@RestController
class ChangePasswordController {

    private final PasswordManagerUseCase passwords;

    ChangePasswordController(PasswordManagerUseCase passwords) {
        this.passwords = passwords;
    }

    @PostMapping("/api/account/change-password")
    ResponseEntity<Object> changePassword(@CurrentAuthenticated UserRole.AuthenticatedRole me,
                                          @RequestBody ChangePasswordRequest request) {
        return passwords.execute(new PasswordManagerUseCase.Change(
                        me.id(),
                        new UserPassword(request.currentPassword()),
                        new UserPassword(request.newPassword())))
                .fold(ok -> ResponseEntity.noContent().<Object>build(), IamErrors::toResponse);
    }

    /** The signed-in user's current password (to authorise the change) and the new one they want. */
    record ChangePasswordRequest(String currentPassword, String newPassword) {
    }
}
