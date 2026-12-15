package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** {@code POST /1/notify/} — the webhook envelope; the payload is under {@code data}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class NotificationRequest {

    private final NotificationData data;

    @JsonCreator
    public NotificationRequest(@JsonProperty("data") NotificationData data) {
        this.data = data;
    }

    public NotificationData getData() {
        return data;
    }
}
