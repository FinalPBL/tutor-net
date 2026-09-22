package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class Fields {
    private Fields() {}

    public static String required(JsonNode j, String n, int max) {
        String v = MergePatch.text(j, n, max);
        if (v == null) throw ApiException.invalid(n, "Required");
        return v;
    }

    public static String choice(JsonNode j, String n, String... allowed) {
        String v = required(j, n, 32);
        if (!Set.of(allowed).contains(v)) throw ApiException.invalid(n, "Use " + String.join(", ", allowed));
        return v;
    }

    public static Integer year(JsonNode j, String n) {
        var v = j.get(n);
        if (v == null || v.isNull()) return null;
        if (!v.isIntegralNumber() || !v.canConvertToInt() || v.intValue() < 1 || v.intValue() > 9999)
            throw ApiException.invalid(n, "Year must be 1..9999 or null");
        return v.intValue();
    }

    public static LocalDate date(JsonNode j, String n) {
        String v = MergePatch.text(j, n, 10);
        if (v == null) return null;
        try {
            return LocalDate.parse(v);
        } catch (Exception e) {
            throw ApiException.invalid(n, "Use YYYY-MM-DD");
        }
    }

    public static BigDecimal amount(JsonNode j) {
        var n = j.get("amount");
        if (n == null || !n.isNumber()) throw ApiException.invalid("amount", "Positive decimal required");
        BigDecimal v = n.decimalValue();
        if (v.signum() <= 0 || v.scale() > 2 || v.compareTo(new BigDecimal("9999999999.99")) > 0)
            throw ApiException.invalid("amount", "Use a positive VND amount with at most 2 decimal places");
        return v;
    }

    public static void page(int p, int s) {
        if (p < 0 || s < 1 || s > 100) throw new ApiException(400, "MALFORMED_REQUEST", "Invalid page or size");
    }
}
