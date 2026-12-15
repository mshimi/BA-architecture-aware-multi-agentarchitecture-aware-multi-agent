package com.example.demo.adminnotification.web;

import com.example.demo.adminnotification.application.ManageAdminSubscriptionsUseCase;
import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin's follow settings ({@code /api/admin/notifications/subscriptions}, ROLE_ADMIN) — read the followable event
 * kinds with which the admin currently follows (defaults applied when they've never customized), and follow /
 * unfollow one.
 */
@RestController
@RequestMapping("/api/admin/notifications/subscriptions")
class AdminSubscriptionController {

    private final ManageAdminSubscriptionsUseCase subscriptions;

    AdminSubscriptionController(ManageAdminSubscriptionsUseCase subscriptions) {
        this.subscriptions = subscriptions;
    }

    /** All followable event kinds + whether the admin follows each. */
    @GetMapping
    AdminSubscriptionsView list(@CurrentAdmin UserRole.AdminRole admin) {
        return AdminSubscriptionsView.of(subscriptions.following(admin.id()));
    }

    /** Follow an event kind. */
    @PutMapping("/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void follow(@CurrentAdmin UserRole.AdminRole admin, @PathVariable AdminEventType type) {
        subscriptions.follow(admin.id(), type);
    }

    /** Unfollow an event kind. */
    @DeleteMapping("/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfollow(@CurrentAdmin UserRole.AdminRole admin, @PathVariable AdminEventType type) {
        subscriptions.unfollow(admin.id(), type);
    }
}
