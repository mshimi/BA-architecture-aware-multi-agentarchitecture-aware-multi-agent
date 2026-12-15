package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** A time-period product opening window on one day. */
@JsonPropertyOrder({"fromTime", "toTime"})
public final class OpeningTime {

    private final String fromTime;
    private final String toTime;

    public OpeningTime(String fromTime, String toTime) {
        this.fromTime = fromTime;
        this.toTime = toTime;
    }

    public String getFromTime() {
        return fromTime;
    }

    public String getToTime() {
        return toTime;
    }
}
