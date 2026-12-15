package com.example.demo.security.internal.web;

import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Returns the current session ({@code GET /api/me}) — identity, role, permissions and locale preferences —
 * for any authenticated principal, including a guest. Lets the frontend rehydrate after a reload (the
 * {@code access_token} cookie is sent automatically) without decoding the JWT itself. The same
 * {@link SessionResponse} shape is returned by the auth endpoints, so the client has one model.
 */
@RestController
class MeController {

    private final SessionResponseAssembler sessions;

    MeController(SessionResponseAssembler sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/api/me")
    SessionResponse me(@CurrentUser UserRole actor) {
        return sessions.fromUserRole(actor);
    }
}
