package com.example.demo.security.internal.web;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithEmail;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.shared.web.SupplierAccessGate;
import com.example.demo.security.internal.config.AuthTokenProperties;
import com.example.demo.security.internal.config.RegistrationAttemptFilter;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import com.example.demo.shared.web.SelectedLanguage;
import com.example.demo.iam.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API edge for authentication ({@code /api/auth/**}, public per the security module's API chain).
 * Translates HTTP requests into {@link AuthenticateUserUseCase} commands and folds the delivery-neutral
 * {@link com.example.demo.shared.domain.Result}: on success it sets the JWT as an {@code HttpOnly}
 * {@code access_token} cookie (never in the body) and returns a {@link SessionResponse} (identity, role,
 * permissions, locale preferences) so the client needs no follow-up {@code /api/me} call. A typed
 * {@link IamException} maps to the matching HTTP status.
 *
 * <p>If the request already carried a guest token (its {@code access_token} cookie), signing in triggers a
 * cart merge via {@link GuestSignInPublisher}, then overwrites the cookie with the user's token.
 *
 * <p>Lives in {@code security} (not {@code iam}) because it composes authentication ({@code iam}), token
 * issuance ({@code security}) and locale preferences ({@code customer}) — {@code security} already depends
 * on {@code iam}, so this is the natural join point without a module cycle.
 */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthenticateUserUseCase authenticate;
    private final VerifyEmailUseCase verifyEmail;
    private final PasswordManagerUseCase passwords;
    private final com.example.demo.iam.ChangeEmailUseCase emailChange;
    private final TokenService tokenService;
    private final AuthCookieFactory cookies;
    private final SessionResponseAssembler sessions;
    private final GuestSignInPublisher guestSignIn;
    private final ObjectProvider<SupplierAccessGate> supplierAccess;
    private final com.example.demo.iam.SessionRevocation sessionRevocation;

    /**
     * The session lifetimes come from {@link AuthTokenProperties}, so the cookie's {@code Max-Age} and the JWT's
     * {@code exp} cannot drift apart — they used to be two constants kept aligned by comment (A6).
     */
    private final AuthTokenProperties tokens;
    private final EmailSendRateLimit emailSends;
    private final RegistrationAttemptFilter registrationAttempts;

    AuthController(AuthenticateUserUseCase authenticate, VerifyEmailUseCase verifyEmail,
                   PasswordManagerUseCase passwords, com.example.demo.iam.ChangeEmailUseCase emailChange,
                   TokenService tokenService,
                   AuthCookieFactory cookies, SessionResponseAssembler sessions, GuestSignInPublisher guestSignIn,
                   AuthTokenProperties tokens, ObjectProvider<SupplierAccessGate> supplierAccess,
                   com.example.demo.iam.SessionRevocation sessionRevocation, EmailSendRateLimit emailSends,
                   RegistrationAttemptFilter registrationAttempts) {
        this.authenticate = authenticate;
        this.verifyEmail = verifyEmail;
        this.passwords = passwords;
        this.emailChange = emailChange;
        this.tokenService = tokenService;
        this.cookies = cookies;
        this.sessions = sessions;
        this.guestSignIn = guestSignIn;
        this.tokens = tokens;
        this.supplierAccess = supplierAccess;
        this.sessionRevocation = sessionRevocation;
        this.emailSends = emailSends;
        this.registrationAttempts = registrationAttempts;
    }

    /**
     * Register with email + password. The storefront locale the visitor signed up in — {@link SelectedLanguage}
     * from the {@code lang} cookie, {@link SelectedCurrency} from the {@code currency} one — rides the command
     * through to {@code IamEvent.UserRegistered}, where the {@code customer} module seeds it onto the new
     * profile. So the very first email already goes out in their language, rather than defaulting to English
     * until they happen to find the language switcher.
     */
    @PostMapping("/register")
    ResponseEntity<Object> register(@RequestBody RegisterRequest request,
                                    @SelectedLanguage Optional<Language> language,
                                    @SelectedCurrency Currency currency,
                                    @CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                    HttpServletRequest servletRequest,
                                    HttpServletResponse response) {
        registrationAttempts.observeInput(servletRequest, request.email(), request.company());
        try {
            var result = respondTo(new RegisterWithEmail(
                    UserName.of(request.firstName(), request.lastName()),
                    new Email(request.email()),
                    new UserPassword(request.password()),
                    language.orElse(Language.ENGLISH),
                    currency.code()), currentToken, response);
            if (result.getBody() instanceof SessionResponse session
                    && session.newlyRegistered() && session.user() != null) {
                registrationAttempts.observeCreated(servletRequest,
                        UUID.fromString(session.user().id()), session.verificationRequired());
            }
            return result;
        } catch (org.springframework.dao.DataIntegrityViolationException raced) {
            // Two simultaneous registrations of the same address: the exists-check passed for both, the
            // unique constraint stopped the second at commit. The loser gets the same answer a plain
            // duplicate does — a race is not a server error.
            return IamErrors.toResponse(new IamException.EmailAlreadyRegistered(new Email(request.email())));
        }
    }

    @PostMapping("/login")
    ResponseEntity<Object> login(@RequestBody LoginRequest request,
                                 @CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                 HttpServletResponse response) {
        return respondTo(new WithEmail(new Email(request.email()), new UserPassword(request.password())),
                currentToken, response);
    }

    /**
     * Sign in / register via Google — the client posts the authorization code it obtained from Google.
     *
     * <p>The signup language travels with it for the same reason as {@code /register}: Google tells us who the
     * visitor is but not which language they were browsing in, so if we do not send our own, a social sign-up
     * lands on a profile with no language at all. It is used only when this call registers them — a returning
     * user keeps whatever they already chose.
     */
    @PostMapping("/google")
    ResponseEntity<Object> google(@RequestBody OAuthRequest request,
                                  @SelectedLanguage Optional<Language> language,
                                  @CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                  HttpServletRequest servletRequest,
                                  HttpServletResponse response) {
        return respondToSocial(new AuthenticateUserUseCase.WithGoogle(request.authorizationCode(),
                language.orElse(Language.ENGLISH)), currentToken, servletRequest, response);
    }

    /** Sign in / register via Apple. Carries the signup language exactly as {@link #google} does. */
    @PostMapping("/apple")
    ResponseEntity<Object> apple(@RequestBody OAuthRequest request,
                                 @SelectedLanguage Optional<Language> language,
                                 @CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                 HttpServletRequest servletRequest,
                                 HttpServletResponse response) {
        return respondToSocial(new AuthenticateUserUseCase.WithApple(request.authorizationCode(),
                language.orElse(Language.ENGLISH)), currentToken, servletRequest, response);
    }

    /** Sign in / register via Facebook. Carries the signup language exactly as {@link #google} does. */
    @PostMapping("/facebook")
    ResponseEntity<Object> facebook(@RequestBody OAuthRequest request,
                                    @SelectedLanguage Optional<Language> language,
                                    @CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                    HttpServletRequest servletRequest,
                                    HttpServletResponse response) {
        return respondToSocial(new AuthenticateUserUseCase.WithFacebook(request.authorizationCode(),
                language.orElse(Language.ENGLISH)), currentToken, servletRequest, response);
    }

    /**
     * Mint or renew a guest session — idempotent. If the request already carries a <em>valid</em> guest
     * token, the same {@code guestId} is re-issued (fresh {@code iat}, cookie lifetime slid forward) so
     * the guest keeps their cart — 200. Otherwise a fresh {@code guestId} is minted — 201. Either way the
     * token is set as the {@code HttpOnly} {@code access_token} cookie and the {@code guestId} echoed in
     * the body. Public; no body required. The token is verified via {@link TokenService#readGuestId}
     * (signature checked, non-guest tokens rejected), never trusted raw.
     */
    @PostMapping("/guest")
    ResponseEntity<Object> guest(@CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                 HttpServletResponse response) {
        Optional<UUID> existing = tokenService.readGuestId(currentToken);
        UUID guestId = existing.orElseGet(UUID::randomUUID);
        setTokenCookie(response, tokenService.issueGuest(guestId), tokens.guestCookieTtl());
        SessionResponse body = new SessionResponse("GUEST", null, List.of(), null, guestId.toString(), false);
        return ResponseEntity.status(existing.isPresent() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    // Disabled: email links open the frontend /verify-email page, which
    // submits the token to POST /api/auth/verify. The frontend does not use this GET endpoint.
    // @GetMapping("/verify")
    // ResponseEntity<Object> verifyByLink(@RequestParam("token") String token) {
    //     return confirm(token);
    // }

    /** Confirm an email address from a posted token (programmatic / SPA). */
    @PostMapping("/verify")
    ResponseEntity<Object> verify(@RequestBody VerifyRequest request) {
        return confirm(request.token());
    }

    /**
     * Re-send the verification link to a pending account. Always 204 (anti-enumeration) — including over
     * the per-address send cap, where nothing is sent: a different status would advertise the throttle.
     */
    @PostMapping("/resend-verification")
    ResponseEntity<Object> resendVerification(@RequestBody ResendVerificationRequest request) {
        Email email = new Email(request.email());
        if (!emailSends.tryAcquire(email.value())) {
            return ResponseEntity.noContent().build();
        }
        return noContentOrFailure(verifyEmail.execute(new VerifyEmailUseCase.Resend(email)));
    }

    /**
     * Begin a forgotten-password reset — emails a reset link. A silent no-op (still 204) for an unknown /
     * non-email account, so it cannot be used to probe which addresses are registered — and equally silent
     * over the per-address send cap, which is what stops us being a mail cannon aimed at one inbox.
     */
    @PostMapping("/forgot-password")
    ResponseEntity<Object> forgotPassword(@RequestBody ForgotPasswordRequest request) {
        Email email = new Email(request.email());
        if (!emailSends.tryAcquire(email.value())) {
            return ResponseEntity.noContent().build();
        }
        return noContentOrFailure(passwords.execute(new PasswordManagerUseCase.Request(email)));
    }

    /**
     * Whether a reset link is still usable — asked by the reset page the moment it opens, so a link
     * that was already used (they work exactly once) or has expired is refused on sight instead of
     * after the user has typed a new password. A read; nothing is consumed. Always 200 — validity is
     * the answer, not an error.
     */
    @GetMapping("/reset-password")
    ResponseEntity<Object> resetTokenState(@RequestParam("token") String token) {
        return ResponseEntity.ok(new ResetTokenState(passwords.resetTokenUsable(token)));
    }

    /** Complete a reset: set a new password using the token from the reset link. */
    @PostMapping("/reset-password")
    ResponseEntity<Object> resetPassword(@RequestBody ResetPasswordRequest request) {
        return noContentOrFailure(passwords.execute(
                new PasswordManagerUseCase.Confirm(request.token(), new UserPassword(request.newPassword()))));
    }

    /**
     * Land an email change: the token from the confirmation link the NEW mailbox received. Unauthenticated
     * on purpose — the link may be opened in a browser with no session, and every session dies in the same
     * act anyway (standing JWTs embed the old address). 409 when a registration raced the token's window
     * and took the address; 400 {@code INVALID_TOKEN} for used/expired/replaced links, one message for all.
     */
    @PostMapping("/email-change/confirm")
    ResponseEntity<Object> confirmEmailChange(@RequestBody EmailChangeConfirmRequest request) {
        return noContentOrFailure(emailChange.execute(new ChangeEmailUseCase.Confirm(request.token())));
    }

    /**
     * Sign out — server-side, not just cookie-side. A user token's whole session is ended through
     * {@link com.example.demo.iam.SessionRevocation}, so a copy of the token taken before this call dies
     * with it (on every device — one cut ends them all, which is the safer reading of "log me out").
     * A guest or invalid token has nothing to revoke and just loses the cookie. Always 204.
     */
    @PostMapping("/logout")
    ResponseEntity<Object> logout(@CookieValue(name = AuthCookieFactory.ACCESS_TOKEN, required = false) String currentToken,
                                  HttpServletResponse response) {
        tokenService.resolve(currentToken)
                .filter(com.example.demo.security.UserRole.AuthenticatedRole.class::isInstance)
                .map(role -> ((com.example.demo.security.UserRole.AuthenticatedRole) role).id())
                .ifPresent(sessionRevocation::endAllSessions);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clearToken().toString());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Object> confirm(String rawToken) {
        return noContentOrFailure(verifyEmail.execute(new VerifyEmailUseCase.Confirm(rawToken)));
    }

    /** Fold a delivery-neutral {@code Result<Void, IamException>} to 204 on success or the mapped error. */
    private static ResponseEntity<Object> noContentOrFailure(Result<Void, IamException> result) {
        return result.fold(ok -> ResponseEntity.noContent().<Object>build(), IamErrors::toResponse);
    }

    private ResponseEntity<Object> respondTo(AuthenticateUserUseCase.Command command, String currentToken,
                                             HttpServletResponse response) {
        return authenticate.execute(command)
                .fold(user -> onAuthenticated(user, currentToken, response), IamErrors::toResponse);
    }

    private ResponseEntity<Object> respondToSocial(AuthenticateUserUseCase.Command command,
            String currentToken, HttpServletRequest request, HttpServletResponse response) {
        var result = respondTo(command, currentToken, response);
        if (result.getStatusCode().is2xxSuccessful()
                && result.getBody() instanceof SessionResponse session && session.user() != null) {
            registrationAttempts.observeInput(request, session.user().email(), null);
            UUID userId = UUID.fromString(session.user().id());
            if (session.newlyRegistered()) {
                registrationAttempts.observeCreated(request, userId, session.verificationRequired());
            } else {
                registrationAttempts.observeSignedIn(request, userId);
            }
        }
        return result;
    }

    private ResponseEntity<Object> onAuthenticated(AuthenticatedUser user, String currentToken,
                                                   HttpServletResponse response) {
        if (!user.canAuthenticate()) {
            // Registered, but the address is not confirmed yet: report the signup and nothing else. No token,
            // no cookie, and no guest-cart handover — the visitor stays the guest they were until they verify,
            // so their cart survives and merges on their first real sign-in.
            return ResponseEntity.status(HttpStatus.CREATED).body(sessions.pendingVerification(user));
        }
        if (isRevokedSupplier(user)) {
            // The credentials are right, but the partner company is suspended/deactivated: no supplier token is
            // minted (supplier F5). @CurrentSupplier resolution enforces the same gate for tokens already out.
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiProblem.of(HttpStatus.FORBIDDEN,
                    "SUPPLIER_ACCESS_REVOKED", "The supplier account is suspended or deactivated"));
        }
        // If they were browsing as a guest, hand their cart over to the account before swapping the cookie.
        guestSignIn.onSignIn(currentToken, user.userId());
        setTokenCookie(response, tokenService.issue(user), tokens.tokenTtl());
        SessionResponse body = sessions.fromAuthenticatedUser(user);
        return ResponseEntity.status(user.newlyRegistered() ? HttpStatus.CREATED : HttpStatus.OK).body(body);
    }

    private void setTokenCookie(HttpServletResponse response, String token, Duration ttl) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.token(token, ttl).toString());
    }

    /**
     * A supplier user whose company is no longer allowed to act (per the {@link SupplierAccessGate}).
     * Gate absent (supplier-less test slice) means no check — the full application always has the bean.
     */
    private boolean isRevokedSupplier(AuthenticatedUser user) {
        if (user.role() != Role.SUPPLIER || user.supplierId() == null) {
            return false;
        }
        SupplierAccessGate gate = supplierAccess.getIfAvailable();
        return gate != null && !gate.allowsSupplierAccess(user.supplierId());
    }

    record RegisterRequest(String firstName, String lastName, String email, String password, String company) {
    }

    record LoginRequest(String email, String password) {
    }

    record OAuthRequest(String authorizationCode) {
    }

    record EmailChangeConfirmRequest(String token) {
    }

    record VerifyRequest(String token) {
    }

    record ResendVerificationRequest(String email) {
    }

    record ForgotPasswordRequest(String email) {
    }

    record ResetPasswordRequest(String token, String newPassword) {
    }

    record ResetTokenState(boolean valid) {
    }

}
