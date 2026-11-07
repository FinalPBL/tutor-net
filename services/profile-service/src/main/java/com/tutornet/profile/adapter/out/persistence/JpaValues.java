package com.tutornet.profile.adapter.out.persistence;

import java.time.*;
import java.util.*;

public final class JpaValues {
    private JpaValues() {}

    public static Instant time(Object o) {
        return o == null ? null : Instant.parse(o.toString());
    }

    public static LocalDate date(Object o) {
        return o == null ? null : LocalDate.parse(o.toString());
    }

    public static Map<String, Object> row(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object v = pairs[i + 1];
            if (v instanceof Instant x) v = java.sql.Timestamp.from(x);
            if (v instanceof LocalDate x) v = java.sql.Date.valueOf(x);
            if (v instanceof Enum<?> x) v = x.name();
            m.put(pairs[i].toString(), v);
        }
        return m;
    }
}
