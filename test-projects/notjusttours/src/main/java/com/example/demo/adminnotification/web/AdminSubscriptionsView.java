package com.example.demo.adminnotification.web;

import com.example.demo.adminnotification.domain.AdminEventType;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * The admin's follow settings for the UI: every followable event kind (its code + label + description + whether the
 * admin currently follows it), so the frontend can render the follow/unfollow toggles with defaults already applied.
 */
record AdminSubscriptionsView(List<EventTypeOption> events) {

    static AdminSubscriptionsView of(Set<AdminEventType> following) {
        List<EventTypeOption> options = Arrays.stream(AdminEventType.values())
                .map(type -> new EventTypeOption(type.name(), type.label(), type.description(),
                        following.contains(type)))
                .toList();
        return new AdminSubscriptionsView(options);
    }

    record EventTypeOption(String code, String label, String description, boolean following) {
    }
}
