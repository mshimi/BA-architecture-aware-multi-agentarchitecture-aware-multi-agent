package com.example.demo.getyourguide.internal.external;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * The endpoints GetYourGuide hosts, as this module calls them: push availability, redeem tickets, reactivate a
 * deactivated option. One implementation talks to {@code supplier-api.getyourguide.com} (or its sandbox); tests
 * script it.
 *
 * <p>Failures are {@link GygClientException} with the HTTP status and, when GetYourGuide sent one, their
 * {@code errorCode} — a 429 (rate limit) and an {@code INVALID_PRODUCT} are the two the callers act on.
 */
public interface GygSupplierApiClient {

    /** {@code POST /1/notify-availability-update} — one product, many slots; 202 when accepted. */
    void notifyAvailabilityUpdate(String productId, List<SlotVacancies> slots);

    /** {@code POST /1/redeem-booking} — every ticket of the GetYourGuide booking is used. */
    void redeemBooking(String gygBookingReference);

    /** {@code POST /1/redeem-ticket} — one ticket code of the GetYourGuide booking is used. */
    void redeemTicket(String ticketCode, String gygBookingReference);

    /** {@code PATCH /1/products/{gygOptionId}/activate} — after an incident deactivated the option. */
    void reactivateProduct(String gygOptionId, String externalProductId);

    /** One slot's figure as the push spells it (time-period products carry their opening window too). */
    record SlotVacancies(OffsetDateTime dateTime, int vacancies, List<OpeningTime> openingTimes,
                         Long cutoffSeconds,String currency,List<RetailPrice> retailPrices) {
        public SlotVacancies {openingTimes=openingTimes==null?List.of():List.copyOf(openingTimes);retailPrices=retailPrices==null?List.of():List.copyOf(retailPrices);}
        public SlotVacancies(OffsetDateTime dateTime,int vacancies,List<OpeningTime> openingTimes){this(dateTime,vacancies,openingTimes,null,null,List.of());}
        public SlotVacancies closed(){return new SlotVacancies(dateTime,0,openingTimes,cutoffSeconds,currency,retailPrices);}
        public SlotVacancies(OffsetDateTime dateTime, int vacancies) {
            this(dateTime, vacancies, List.of());
        }
    }

    record RetailPrice(String category,long price){}

    record OpeningTime(String fromTime, String toTime) {
    }

    /** A call GetYourGuide did not accept. */
    final class GygClientException extends RuntimeException {
        private final int status;
        private final String errorCode;

        public GygClientException(int status, String errorCode, String message) {
            super("GetYourGuide answered " + status + (errorCode == null ? "" : " " + errorCode)
                    + (message == null ? "" : ": " + message));
            this.status = status;
            this.errorCode = errorCode;
        }

        public int status() {
            return status;
        }

        public String errorCode() {
            return errorCode;
        }

        public boolean rateLimited() {
            return status == 429;
        }

        public boolean invalidProduct() {
            return "INVALID_PRODUCT".equals(errorCode);
        }
    }
}
