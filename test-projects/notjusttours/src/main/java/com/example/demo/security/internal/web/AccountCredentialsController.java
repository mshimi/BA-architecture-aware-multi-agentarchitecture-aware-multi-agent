package com.example.demo.security.internal.web;

import com.example.demo.iam.ManageCredentialsUseCase;
import com.example.demo.iam.SignupSource;
import com.example.demo.security.CurrentAuthenticated;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.ApiProblem;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in account's sign-in methods ({@code /api/account/credentials}) — list, link, unlink. On the
 * authenticated {@code /api/account} family like its change-password/change-email siblings, for the same
 * reasons (chain-fallback auth, CSRF'd writes, the account from the token). Linking takes a fresh
 * authorization code from the same browser OAuth dance a login uses — the backend exchanges it with the
 * provider, so possession of the identity is proven server-side. {@code EMAIL} is not a linkable provider
 * here (400): a password is set through its own flow, or not at all.
 */
@RestController
@RequestMapping("/api/account/credentials")
class AccountCredentialsController {

    private final ManageCredentialsUseCase credentials;

    AccountCredentialsController(ManageCredentialsUseCase credentials) {
        this.credentials = credentials;
    }

    @GetMapping
    List<ManageCredentialsUseCase.SignInMethod> list(@CurrentAuthenticated UserRole.AuthenticatedRole me) {
        return credentials.list(me.id());
    }

    @PostMapping("/{provider}")
    ResponseEntity<Object> link(@CurrentAuthenticated UserRole.AuthenticatedRole me,
                                @PathVariable String provider, @RequestBody LinkRequest request) {
        SignupSource source = oauthProvider(provider);
        if (source == null) {
            return badProvider(provider);
        }
        return credentials.link(me.id(), source, request.authorizationCode())
                .fold(ok -> ResponseEntity.noContent().<Object>build(), IamErrors::toResponse);
    }

    @DeleteMapping("/{provider}")
    ResponseEntity<Object> unlink(@CurrentAuthenticated UserRole.AuthenticatedRole me,
                                  @PathVariable String provider) {
        SignupSource source = oauthProvider(provider);
        if (source == null) {
            return badProvider(provider);
        }
        return credentials.unlink(me.id(), source)
                .fold(ok -> ResponseEntity.noContent().<Object>build(), IamErrors::toResponse);
    }

    /** The OAuth providers only — {@code EMAIL} and unknown names answer null. Case-insensitive. */
    private static SignupSource oauthProvider(String raw) {
        try {
            SignupSource source = SignupSource.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            return source == SignupSource.EMAIL ? null : source;
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static ResponseEntity<Object> badProvider(String provider) {
        return ResponseEntity.badRequest().body(ApiProblem.of(HttpStatus.BAD_REQUEST, "UNKNOWN_PROVIDER",
                "Not a linkable provider: " + provider));
    }

    record LinkRequest(String authorizationCode) {
    }
}
