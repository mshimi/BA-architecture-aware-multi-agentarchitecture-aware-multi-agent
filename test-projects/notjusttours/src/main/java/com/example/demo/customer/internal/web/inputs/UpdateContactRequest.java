package com.example.demo.customer.internal.web.inputs;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

/**
 * Body for {@code PATCH /api/customer/profile/contact} — the numbers a customer can be reached on.
 *
 * <p><strong>Replaces the whole contact block.</strong> Omitting {@code phone} clears it, which also clears
 * WhatsApp when WhatsApp was following it. That is the honest reading of "this is my contact information now".
 *
 * <p>Which channels the customer allows is <em>not</em> here — that is the ranked list on
 * {@code PATCH /communications}. This endpoint only sets the addresses those channels deliver to.
 *
 * <p>A class rather than a record so it can carry the {@code @AssertTrue} cross-field checks; deserialized and
 * read exactly like a record.
 *
 * <p>Numbers are accepted with the punctuation people actually type — spaces, hyphens, brackets, a leading
 * {@code +} — but must carry 7 to 15 digits, the E.164 range. A number outside it cannot be dialled or reach
 * WhatsApp, so accepting it would only defer the failure to the moment somebody needed to call the customer.
 */
public class UpdateContactRequest {

    /** Digits with optional formatting; validated for digit count by {@link #isPhonePlausible()}. */
    static final String PHONE_SHAPE = "^\\+?[0-9 ()./\\-]{6,25}$";

    @Pattern(regexp = PHONE_SHAPE, message = "phone must be a plausible telephone number")
    private String phone;

    /**
     * Whether WhatsApp reaches them on {@link #phone}. When true, {@code whatsappNumber} must be omitted —
     * sending both is contradictory, and silently picking one would hide the caller's mistake.
     */
    private boolean whatsappSameAsPhone;

    /** A separate WhatsApp number. Only meaningful when {@link #whatsappSameAsPhone} is false. */
    @Pattern(regexp = PHONE_SHAPE, message = "whatsappNumber must be a plausible telephone number")
    private String whatsappNumber;

    public String phone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public boolean whatsappSameAsPhone() {
        return whatsappSameAsPhone;
    }

    public void setWhatsappSameAsPhone(boolean whatsappSameAsPhone) {
        this.whatsappSameAsPhone = whatsappSameAsPhone;
    }

    public String whatsappNumber() {
        return whatsappNumber;
    }

    public void setWhatsappNumber(String whatsappNumber) {
        this.whatsappNumber = whatsappNumber;
    }

    /** E.164 allows 7–15 digits; anything else is not a number anyone can ring. */
    @AssertTrue(message = "phone must contain between 7 and 15 digits")
    boolean isPhonePlausible() {
        return digitsInRange(phone);
    }

    @AssertTrue(message = "whatsappNumber must contain between 7 and 15 digits")
    boolean isWhatsappPlausible() {
        return digitsInRange(whatsappNumber);
    }

    /** "Same as phone" and a separate number are mutually exclusive claims — reject rather than guess. */
    @AssertTrue(message = "whatsappNumber must be omitted when whatsappSameAsPhone is true")
    boolean isWhatsappUnambiguous() {
        return !whatsappSameAsPhone || isBlank(whatsappNumber);
    }

    /** Nothing can follow a phone that was not given. */
    @AssertTrue(message = "whatsappSameAsPhone requires a phone number")
    boolean isWhatsappFollowable() {
        return !whatsappSameAsPhone || !isBlank(phone);
    }

    private static boolean digitsInRange(String value) {
        if (isBlank(value)) {
            return true; // absent is allowed; @Pattern covers the shape when present
        }
        long digits = value.chars().filter(Character::isDigit).count();
        return digits >= 7 && digits <= 15;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
