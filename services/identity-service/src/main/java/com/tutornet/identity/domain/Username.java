package com.tutornet.identity.domain;

import java.util.Locale;
import java.util.Set;

public final class Username {
    private Username() {}

    public static String normalize(String value) {
        if (value == null) throw new IllegalArgumentException("Invalid username");
        String name = value.strip().toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z][a-z0-9_]{2,31}")
                || Set.of("admin", "administrator", "root", "system", "support", "tutornet", "api", "me")
                        .contains(name)) throw new IllegalArgumentException("Invalid username");
        return name;
    }
}
