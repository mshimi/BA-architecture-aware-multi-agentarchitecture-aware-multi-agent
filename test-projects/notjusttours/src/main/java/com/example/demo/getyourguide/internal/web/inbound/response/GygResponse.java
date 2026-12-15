package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The one shape every inbound answer has, always under HTTP 200: EITHER {@code {"data": …}} OR
 * {@code {"errorCode": "…", "errorMessage": "…", …extras}} — never both. Anything but 200 is read by
 * GetYourGuide as a transport failure, so even authorisation and validation failures travel this way.
 *
 * <p>{@code extras} are the error-specific siblings the contract adds next to the code — {@code ticketCategory}
 * on {@code INVALID_TICKET_CATEGORY}, {@code participantsConfiguration} / {@code groupConfiguration} on
 * {@code INVALID_PARTICIPANTS_CONFIGURATION}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class GygResponse {

    private final Object data;
    private final String errorCode;
    private final String errorMessage;
    private final Map<String, Object> extras;

    private GygResponse(Object data, String errorCode, String errorMessage, Map<String, Object> extras) {
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.extras = extras == null ? Map.of() : Map.copyOf(extras);
    }

    /** A success; {@code data} may be an empty object for the calls that return nothing (cancellations). */
    public static GygResponse ok(Object data) {
        return new GygResponse(data == null ? Map.of() : data, null, null, null);
    }

    public static GygResponse error(GygErrorCode code, String message) {
        return new GygResponse(null, code.name(), message, null);
    }

    public static GygResponse error(GygErrorCode code, String message, Map<String, Object> extras) {
        return new GygResponse(null, code.name(), message, extras);
    }

    public Object getData() {
        return data;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    @JsonAnyGetter
    public Map<String, Object> getExtras() {
        return extras;
    }

    @JsonIgnore
    public boolean isError() {
        return errorCode != null;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof GygResponse that
                && Objects.equals(data, that.data) && Objects.equals(errorCode, that.errorCode)
                && Objects.equals(errorMessage, that.errorMessage) && extras.equals(that.extras);
    }

    @Override
    public int hashCode() {
        return Objects.hash(data, errorCode, errorMessage, extras);
    }

    @Override
    public String toString() {
        var text = new LinkedHashMap<String, Object>();
        if (data != null) {
            text.put("data", data);
        }
        if (errorCode != null) {
            text.put("errorCode", errorCode);
            text.put("errorMessage", errorMessage);
            text.putAll(extras);
        }
        return "GygResponse" + text;
    }
}
