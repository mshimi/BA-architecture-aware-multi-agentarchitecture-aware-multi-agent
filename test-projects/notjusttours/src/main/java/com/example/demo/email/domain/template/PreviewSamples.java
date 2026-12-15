package com.example.demo.email.domain.template;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stand-in values for a preview — what each placeholder is filled with when an admin is looking at their own
 * draft rather than at a real send.
 *
 * <p>Chosen to be obviously fake but realistically SHAPED: a long-ish name, a token-bearing URL, a real
 * booking-reference format. A preview filled with {@code "x"} would make every template look fine and hide the
 * two things a preview is for — copy that overflows, and a line that reads wrongly once a real value lands in
 * it.
 */
public final class PreviewSamples {

    private PreviewSamples() {
    }

    /** A value for every placeholder {@code kind} declares — never partial, so a preview never shows braces. */
    public static Map<String, String> forKind(EmailTemplateKind kind) {
        Map<String, String> model = new LinkedHashMap<>();
        for (String variable : kind.variables()) {
            model.put(variable, sample(variable));
        }
        return model;
    }

    private static String sample(String variable) {
        return switch (variable) {
            case "displayName" -> "Alexandra Whitfield";
            case "verifyLink" -> "https://notjusttours.com/verify-email?token=sample-token-9f2c41ab";
            case "resetLink" -> "https://notjusttours.com/reset-password?token=sample-token-9f2c41ab";
            case "validUntil" -> "Aug 7, 2026, 5:30 PM";
            case "reference" -> "BKG-4C7X2M";
            case "orderReference" -> "ORD-9K3TQ8";
            case "total" -> "184.50 EUR";
            case "reviewLink" -> "https://notjusttours.com/review/BKG-4C7X2M";
            case "pickupPoint" -> "Steigenberger Al Dau Beach Hotel (main lobby)";
            case "pickupAt" -> "Aug 14, 2026, 7:30 AM";
            case "excerpt" -> "We have refunded the pickup difference to your card — it should appear in 3–5 days.";
            case "subject" -> "Lost item on the Luxor day trip";
            case "category" -> "BOOKING";
            case "companyName" -> "Hurghada Sun Tours";
            case "settlement" -> "Still payable to you despite the cancellation: 120.00 EUR\n"
                    + "Released by this cancellation: 230.00 EUR";
            case "excursion" -> "Luxor Day Trip with Valley of the Kings";
            case "date" -> "Aug 14, 2026";
            case "timeSlot" -> "07:30";
            case "party" -> "2 adults, 1 child (age 7)";
            case "answerUntil" -> "Aug 8, 2026, 5:30 PM";
            case "payLink" -> "https://notjusttours.com/checkout?order=ORD-9K3TQ8";
            case "payUntil" -> "Aug 10, 2026, 5:30 PM";
            case "note" -> "The boat is fully booked on that day.";
            // A variable added to the enum without a sample still previews, just visibly unfilled.
            default -> "<" + variable + ">";
        };
    }
}
