package com.example.demo.getyourguide.internal.audit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

/** Allowlist: unknown fields, free text, traveler details and redeemable tickets never leave capture. */
final class GygAuditSanitizer {
    private static final Set<String> CONTAINERS = Set.of("data", "bookingItems", "productDetails",
            "availabilities", "pricesByCategory", "retailPrices", "vacanciesByCategory",
            "pricingCategories", "participantsConfiguration", "groupConfiguration");
    private static final Set<String> VALUES = Set.of("productId", "supplierId", "optionId", "gygTourOptionId",
            "reservationReference", "bookingReference", "gygBookingReference", "gygActivityReference",
            "dateTime", "fromDateTime", "toDateTime", "expiration", "currency", "language", "category",
            "ticketCategory", "priceType", "notificationType", "errorCode", "quantity", "count",
            "vacancies", "cutoffSeconds", "price", "min", "max", "minAge", "maxAge", "groupSize");
    private static final Set<String> QUERY = Set.of("productId", "supplierId", "fromDateTime", "toDateTime");
    private final JsonMapper mapper = JsonMapper.builder().build();

    GygRequestAuditEvent.Body body(byte[] bytes, long observed, String contentType, boolean unread) {
        var state = GygRequestAuditEvent.BodyState.EMPTY;
        if (unread) state = GygRequestAuditEvent.BodyState.NOT_READ;
        else if (observed > bytes.length) state = GygRequestAuditEvent.BodyState.TOO_LARGE;
        else if (bytes.length > 0) {
            if (contentType == null || !(contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/json")
                    || contentType.split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT).endsWith("+json"))) {
                state = GygRequestAuditEvent.BodyState.NON_JSON;
            } else {
                try {
                    var value = mapper.readValue(bytes, Object.class);
                    if (!(value instanceof Map<?, ?>)) throw new IllegalArgumentException("not an object");
                    return new GygRequestAuditEvent.Body(GygRequestAuditEvent.BodyState.JSON,
                            mapper.writeValueAsString(clean(value, 0)), observed);
                } catch (RuntimeException ignored) {
                    state = GygRequestAuditEvent.BodyState.INVALID_JSON;
                }
            }
        }
        return new GygRequestAuditEvent.Body(state, null, observed);
    }

    String errorCode(GygRequestAuditEvent.Body response) {
        if (response.json() == null) return null;
        var value = mapper.readValue(response.json(), Map.class).get("errorCode");
        return value instanceof String code && code.matches("[A-Z_]{1,80}") ? code : null;
    }

    Map<String, String> query(Map<String, String[]> parameters) {
        var result = new LinkedHashMap<String, String>();
        QUERY.forEach(key -> {
            var values = parameters.get(key);
            if (values != null && values.length == 1 && values[0] != null) result.put(key, scalar(values[0]).toString());
        });
        return result;
    }

    private Object clean(Object value, int depth) {
        if (depth > 12) return "[OMITTED:DEPTH]";
        if (value instanceof Map<?, ?> map) {
            var result = new LinkedHashMap<String, Object>();
            int redacted = 0;
            for (var entry : map.entrySet()) {
                var key = entry.getKey().toString();
                if (CONTAINERS.contains(key)) result.put(key, clean(entry.getValue(), depth + 1));
                else if (VALUES.contains(key)) result.put(key, scalar(entry.getValue()));
                else redacted++;
            }
            if (redacted > 0) result.put("_redactedFields", redacted);
            return result;
        }
        if (value instanceof List<?> list) {
            var result = new ArrayList<Object>();
            for (int i = 0; i < Math.min(list.size(), 100); i++) result.add(clean(list.get(i), depth + 1));
            if (list.size() > 100) result.add("[OMITTED:ITEM_LIMIT]");
            return result;
        }
        // Containers must not provide a back door for arbitrary strings.
        return "[REDACTED]";
    }

    private Object scalar(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) return value;
        if (value instanceof String text && text.matches("[A-Za-z0-9_:.+/-]{1,160}")) return text;
        return "[REDACTED]";
    }
}
