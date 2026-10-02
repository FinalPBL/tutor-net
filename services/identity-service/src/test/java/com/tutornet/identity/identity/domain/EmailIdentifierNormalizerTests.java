package com.tutornet.identity.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailIdentifierNormalizerTests {

    @Test
    void stripAndLowercaseWhilePreservingDisplayCase() {
        var result = EmailIdentifierNormalizer.normalize("\u2003  Huan@Gmail.com \t");
        assertThat(result.value()).isEqualTo("Huan@Gmail.com");
        assertThat(result.normalized()).isEqualTo("huan@gmail.com");
    }

    @Test
    @ResourceLock("java.util.Locale.default")
    void normalizeIndependentlyOfDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale display = Locale.getDefault(Locale.Category.DISPLAY);
        Locale format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(EmailIdentifierNormalizer.normalize("I@IDENTITY.COM").normalized())
                    .isEqualTo("i@identity.com");
        } finally {
            Locale.setDefault(original);
            Locale.setDefault(Locale.Category.DISPLAY, display);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    @Test
    void preserveDotsTagsAndNormalizeIdempotently() {
        var result = EmailIdentifierNormalizer.normalize(" Hu.An+Tag@Gmail.com ");
        assertThat(result.normalized()).isEqualTo("hu.an+tag@gmail.com");
        assertThat(EmailIdentifierNormalizer.normalize(result.normalized()).normalized())
                .isEqualTo(result.normalized());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void rejectMissingInput(String input) {
        assertThatThrownBy(() -> EmailIdentifierNormalizer.normalize(input))
                .isInstanceOfSatisfying(InvalidEmailIdentifierException.class, error -> assertThat(error.getReason())
                        .isEqualTo(
                                input == null
                                        ? InvalidEmailIdentifierException.Reason.NULL
                                        : InvalidEmailIdentifierException.Reason.BLANK));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "user",
                "@example.com",
                "user@",
                "u@@example.com",
                "u@localhost",
                ".u@example.com",
                "u.@example.com",
                "u..x@example.com",
                "u@.example.com",
                "u@example.com.",
                "u@example..com",
                "u@-example.com",
                "u@example-.com",
                "u@ex_ample.com",
                "u ser@example.com",
                "u@exam ple.com",
                "u\nser@example.com",
                "u\u0000@example.com",
                "\"user\"@example.com",
                "u@[127.0.0.1]",
                "ü@example.com",
                "u@éxample.com",
                "User <u@example.com>",
                "u@example.com\u00a0"
            })
    void rejectUnsupportedSyntaxWithoutLeakingInput(String input) {
        assertThatThrownBy(() -> EmailIdentifierNormalizer.normalize(input))
                .isInstanceOfSatisfying(InvalidEmailIdentifierException.class, error -> {
                    assertThat(error.getReason()).isEqualTo(InvalidEmailIdentifierException.Reason.MALFORMED);
                    assertThat(error.getMessage()).doesNotContain(input);
                });
    }

    @Test
    void acceptSupportedLocalCharactersAndDomainLabels() {
        String input = "AZ09!#$%&'*+-/=?^_`{|}~.x@a-b.c";
        assertThat(EmailIdentifierNormalizer.normalize(input).normalized()).isEqualTo(input.toLowerCase(Locale.ROOT));
    }

    @Test
    void enforceTotalLocalAndLabelLengthBoundaries() {
        String local = "a".repeat(64);
        String domain = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
        String maximum = local + "@" + domain;
        assertThat(maximum).hasSize(254);
        assertThat(EmailIdentifierNormalizer.normalize(" " + maximum + " ").value())
                .isEqualTo(maximum);
        for (String input : new String[] {maximum + "d", local + "a@x.com", "u@" + "b".repeat(64) + ".com"}) {
            assertThatThrownBy(() -> EmailIdentifierNormalizer.normalize(input))
                    .isInstanceOfSatisfying(
                            InvalidEmailIdentifierException.class, error -> assertThat(error.getReason())
                                    .isEqualTo(InvalidEmailIdentifierException.Reason.TOO_LONG));
        }
    }
}
