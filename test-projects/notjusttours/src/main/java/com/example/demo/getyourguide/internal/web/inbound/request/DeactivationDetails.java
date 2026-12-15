package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The incident behind a {@code PRODUCT_DEACTIVATION} — what failed, for which booking, and how. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class DeactivationDetails {

    private final String failedRequestType;
    private final String deactivationTimestamp;
    private final String gygBookingReference;
    private final String travellers;
    private final String errorType;
    private final String errorMessageReceived;
    private final String vacanciesReceivedAfterGetAvailability;
    private final String activityStartTime;
    private final String activityTimeZone;

    @JsonCreator
    public DeactivationDetails(
            @JsonProperty("failedRequestType") String failedRequestType,
            @JsonProperty("deactivationTimestamp") String deactivationTimestamp,
            @JsonProperty("gygBookingReference") String gygBookingReference,
            @JsonProperty("travellers") String travellers,
            @JsonProperty("errorType") String errorType,
            @JsonProperty("errorMessageReceived") String errorMessageReceived,
            @JsonProperty("vacanciesReceivedAfterGetAvailability") String vacanciesReceivedAfterGetAvailability,
            @JsonProperty("activityStartTime") String activityStartTime,
            @JsonProperty("activityTimeZone") String activityTimeZone) {
        this.failedRequestType = failedRequestType;
        this.deactivationTimestamp = deactivationTimestamp;
        this.gygBookingReference = gygBookingReference;
        this.travellers = travellers;
        this.errorType = errorType;
        this.errorMessageReceived = errorMessageReceived;
        this.vacanciesReceivedAfterGetAvailability = vacanciesReceivedAfterGetAvailability;
        this.activityStartTime = activityStartTime;
        this.activityTimeZone = activityTimeZone;
    }

    public String getFailedRequestType() {
        return failedRequestType;
    }

    public String getDeactivationTimestamp() {
        return deactivationTimestamp;
    }

    public String getGygBookingReference() {
        return gygBookingReference;
    }

    public String getTravellers() {
        return travellers;
    }

    public String getErrorType() {
        return errorType;
    }

    public String getErrorMessageReceived() {
        return errorMessageReceived;
    }

    public String getVacanciesReceivedAfterGetAvailability() {
        return vacanciesReceivedAfterGetAvailability;
    }

    public String getActivityStartTime() {
        return activityStartTime;
    }

    public String getActivityTimeZone() {
        return activityTimeZone;
    }
}
