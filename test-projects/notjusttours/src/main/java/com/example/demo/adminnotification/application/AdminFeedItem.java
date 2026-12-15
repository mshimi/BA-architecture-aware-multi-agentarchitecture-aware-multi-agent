package com.example.demo.adminnotification.application;

import com.example.demo.adminnotification.domain.AdminNotification;

/** One notification in an admin's feed, paired with whether <em>that</em> admin has read it (read state is per-admin). */
public record AdminFeedItem(AdminNotification notification, boolean read) {
}
