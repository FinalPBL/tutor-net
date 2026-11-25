package com.tutornet.socialcontent.platform.web;

import com.tutornet.socialcontent.platform.web.error.InvalidEtagException;
import com.tutornet.socialcontent.platform.web.error.PreconditionFailedException;
import com.tutornet.socialcontent.platform.web.error.PreconditionRequiredException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public final class VersionEtag {
    private VersionEtag() {}

    public static String fromVersion(long version) {
        return "\"" + version + "\"";
    }

    public static boolean matches(String ifMatch, long currentVersion) {
        if (ifMatch == null || ifMatch.isBlank()) throw new PreconditionRequiredException();
        String header = ifMatch.trim();
        if ("*".equals(header)) return true;
        Set<Long> versions = Arrays.stream(header.split(","))
                .map(String::trim)
                .map(VersionEtag::parseStrongNumericTag)
                .collect(Collectors.toSet());
        return versions.contains(currentVersion);
    }

    public static void requireMatch(String ifMatch, long currentVersion) {
        if (!matches(ifMatch, currentVersion)) throw new PreconditionFailedException();
    }

    private static long parseStrongNumericTag(String value) {
        if (value.startsWith("W/")) {
            throw new InvalidEtagException("Weak ETags are not accepted by If-Match for state-changing requests.");
        }
        if (!value.matches("\"[0-9]+\"")) {
            throw new InvalidEtagException("If-Match must contain '*' or one or more strong numeric entity-tags.");
        }
        try {
            return Long.parseLong(value.substring(1, value.length() - 1));
        } catch (NumberFormatException ex) {
            throw new InvalidEtagException("If-Match entity-tag is outside the supported numeric range.");
        }
    }
}
