package com.tutornet.socialcontent.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.socialcontent.platform.web.error.InvalidEtagException;
import com.tutornet.socialcontent.platform.web.error.PreconditionFailedException;
import org.junit.jupiter.api.Test;

class VersionEtagTest {
    @Test
    void supportsStrongTagListsAndWildcard() {
        assertThat(VersionEtag.matches("\"1\", \"7\"", 7)).isTrue();
        assertThat(VersionEtag.matches("*", 99)).isTrue();
    }

    @Test
    void rejectsWeakTags() {
        assertThatThrownBy(() -> VersionEtag.matches("W/\"1\"", 1)).isInstanceOf(InvalidEtagException.class);
    }

    @Test
    void requireMatchFailsWhenNoTagMatches() {
        assertThatThrownBy(() -> VersionEtag.requireMatch("\"1\", \"2\"", 3))
                .isInstanceOf(PreconditionFailedException.class);
    }
}
