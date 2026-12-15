package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** {@code POST /1/book/} — the envelope; the payload is under {@code data}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class BookRequest {

    private final BookData data;

    @JsonCreator
    public BookRequest(@JsonProperty("data") BookData data) {
        this.data = data;
    }

    public BookData getData() {
        return data;
    }
}
