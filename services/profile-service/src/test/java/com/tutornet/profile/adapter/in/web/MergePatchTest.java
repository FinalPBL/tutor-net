package com.tutornet.profile.adapter.in.web;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.profile.application.error.ApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MergePatchTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void omissionAndNullRemainDistinguishable() {
        assertThat(json.readTree("{}").has("fullName")).isFalse();
        var patch = json.readTree("{\"fullName\":null}");
        assertThat(patch.has("fullName")).isTrue();
        assertThat(MergePatch.text(patch, "fullName", 150)).isNull();
    }

    @Test
    void rejectsReadOnlyAndUnknownProperties() {
        for (String field : new String[] {"userId", "visibility", "roles", "typo"}) {
            assertThatThrownBy(() -> MergePatch.allowed(json.readTree("{\"" + field + "\":null}"), "fullName"))
                    .isInstanceOf(ApiException.class);
        }
    }

    @Test
    void rejectsNegativeFractionAndStringYears() {
        for (String value : new String[] {"-1", "0.5", "\"0\"", "2147483648"})
            assertThatThrownBy(() -> MergePatch.years(json.readTree("{\"experienceYears\":" + value + "}")))
                    .isInstanceOf(ApiException.class);
        assertThat(MergePatch.years(json.readTree("{\"experienceYears\":0}"))).isZero();
    }

    @Test
    void rejectsBlankAndOversizedNames() {
        assertThatThrownBy(() -> MergePatch.text(json.readTree("{\"fullName\":\"   \"}"), "fullName", 150))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() ->
                        MergePatch.text(json.readTree("{\"fullName\":\"" + "a".repeat(151) + "\"}"), "fullName", 150))
                .isInstanceOf(ApiException.class);
    }
}
