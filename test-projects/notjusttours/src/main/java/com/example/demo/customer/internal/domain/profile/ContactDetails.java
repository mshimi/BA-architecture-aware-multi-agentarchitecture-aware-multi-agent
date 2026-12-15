package com.example.demo.customer.internal.domain.profile;

import com.example.demo.customer.ContactChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * How to reach a customer: their phone number, the number they use on WhatsApp, and the
 * {@link ContactChannel} they prefer for non-transactional outreach. Numbers are stored as entered,
 * normalisation deferred to the application edge. A value object owned by {@link CustomerProfile}.
 *
 * <p><strong>WhatsApp is usually — but not always — the same number.</strong> A guest abroad often keeps
 * WhatsApp on their home SIM while giving a local number for calls, so the two must be able to differ.
 * Rather than storing the number twice and letting the copies drift when they update their phone,
 * {@link #whatsappSameAsPhone} says "follow the phone" and {@link #whatsapp()} resolves it on read. A separate
 * number is only stored when it genuinely is separate.
 *
 * <p><strong>Which channels they allow, and in what order, is not here</strong> — it is the one ranked list on
 * {@link CommunicationPreferences}. This record holds only the addresses those channels are delivered to. The
 * two used to be split across a {@code preferredChannel} here and a set of opt-ins there, which let a profile
 * say "prefer WhatsApp" while WhatsApp was switched off; one list cannot contradict itself.
 */
@Embeddable
public record ContactDetails(

        @Column(name = "phone")
        String phone,

        /**
         * Whether WhatsApp reaches them on {@link #phone()}. True is the common case and keeps the two in step;
         * when true, {@link #whatsappNumber()} is not stored.
         */
        @Column(name = "whatsapp_same_as_phone")
        boolean whatsappSameAsPhone,

        /** The separate WhatsApp number, stored only when it differs from the phone. Read {@link #whatsapp()}. */
        @Column(name = "whatsapp_number")
        String whatsappNumber) {

    public ContactDetails {
        phone = blankToNull(phone);
        whatsappNumber = blankToNull(whatsappNumber);
        // "same as phone" with no phone reaches nobody; a stored number equal to the phone *is* the same number
        if (phone == null) {
            whatsappSameAsPhone = false;
        } else if (phone.equals(whatsappNumber)) {
            whatsappSameAsPhone = true;
        }
        if (whatsappSameAsPhone) {
            whatsappNumber = null;
        }
    }

    /** No phone yet. */
    public static ContactDetails empty() {
        return new ContactDetails(null, false, null);
    }

    /** A customer reachable on one number for everything, including WhatsApp. */
    public static ContactDetails onOneNumber(String phone) {
        return new ContactDetails(phone, phone != null && !phone.isBlank(), null);
    }

    /** The number to message on WhatsApp — the separate one when set, otherwise the phone. Null when neither. */
    public String whatsapp() {
        return whatsappSameAsPhone ? phone : whatsappNumber;
    }

    public boolean hasPhone() {
        return phone != null;
    }

    public boolean hasWhatsapp() {
        return whatsapp() != null;
    }

    /** Whether {@code channel} has an address on file to deliver to. Email always does. */
    public boolean canReachOn(ContactChannel channel) {
        return switch (channel) {
            case EMAIL -> true;
            case SMS, PHONE -> hasPhone();
            case WHATSAPP -> hasWhatsapp();
        };
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
