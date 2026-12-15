package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A webhook notification. Today the one type that matters is {@code PRODUCT_DEACTIVATION}; anything else is
 * acknowledged and logged — a webhook is never the place to argue.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class NotificationData {

    private final String notificationType;
    private final String description;
    private final String supplierName;
    private final String integrationName;
    private final String dateTime;
    private final NotifiedProduct productDetails;
    private final DeactivationDetails notificationDetails;

    @JsonCreator
    public NotificationData(
            @JsonProperty("notificationType") String notificationType,
            @JsonProperty("description") String description,
            @JsonProperty("supplierName") String supplierName,
            @JsonProperty("integrationName") String integrationName,
            @JsonProperty("dateTime") String dateTime,
            @JsonProperty("productDetails") NotifiedProduct productDetails,
            @JsonProperty("notificationDetails") DeactivationDetails notificationDetails) {
        this.notificationType = notificationType;
        this.description = description;
        this.supplierName = supplierName;
        this.integrationName = integrationName;
        this.dateTime = dateTime;
        this.productDetails = productDetails;
        this.notificationDetails = notificationDetails;
    }

    public String getNotificationType() {
        return notificationType;
    }

    public String getDescription() {
        return description;
    }

    public String getSupplierName() {
        return supplierName;
    }

    public String getIntegrationName() {
        return integrationName;
    }

    public String getDateTime() {
        return dateTime;
    }

    public NotifiedProduct getProductDetails() {
        return productDetails;
    }

    public DeactivationDetails getNotificationDetails() {
        return notificationDetails;
    }
}
