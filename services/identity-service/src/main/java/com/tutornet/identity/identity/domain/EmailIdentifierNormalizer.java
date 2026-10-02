package com.tutornet.identity.identity.domain;

import static com.tutornet.identity.identity.domain.InvalidEmailIdentifierException.Reason.BLANK;
import static com.tutornet.identity.identity.domain.InvalidEmailIdentifierException.Reason.MALFORMED;
import static com.tutornet.identity.identity.domain.InvalidEmailIdentifierException.Reason.NULL;
import static com.tutornet.identity.identity.domain.InvalidEmailIdentifierException.Reason.TOO_LONG;

import java.util.Locale;
import java.util.regex.Pattern;

/** TutorNET's supported ASCII email policy; does not establish mailbox ownership. */
public final class EmailIdentifierNormalizer {

    private static final Pattern LOCAL = Pattern.compile("[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]+");
    private static final Pattern LABEL = Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?");

    private EmailIdentifierNormalizer() {}

    public record Result(String value, String normalized) {}

    public static Result normalize(String rawEmail) {
        if (rawEmail == null) {
            throw new InvalidEmailIdentifierException(NULL);
        }
        String value = rawEmail.strip();
        if (value.isEmpty()) {
            throw new InvalidEmailIdentifierException(BLANK);
        }
        if (value.length() > 254) {
            throw new InvalidEmailIdentifierException(TOO_LONG);
        }
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@') || at == value.length() - 1) {
            throw new InvalidEmailIdentifierException(MALFORMED);
        }
        String local = value.substring(0, at);
        if (local.length() > 64) {
            throw new InvalidEmailIdentifierException(TOO_LONG);
        }
        if (!LOCAL.matcher(local).matches() || local.startsWith(".") || local.endsWith(".") || local.contains("..")) {
            throw new InvalidEmailIdentifierException(MALFORMED);
        }
        String[] labels = value.substring(at + 1).split("\\.", -1);
        if (labels.length < 2) {
            throw new InvalidEmailIdentifierException(MALFORMED);
        }
        for (String label : labels) {
            if (label.length() > 63) {
                throw new InvalidEmailIdentifierException(TOO_LONG);
            }
            if (!LABEL.matcher(label).matches()) {
                throw new InvalidEmailIdentifierException(MALFORMED);
            }
        }
        return new Result(value, value.toLowerCase(Locale.ROOT));
    }
}
