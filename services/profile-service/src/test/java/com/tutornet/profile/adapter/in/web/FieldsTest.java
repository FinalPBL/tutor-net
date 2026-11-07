package com.tutornet.profile.adapter.in.web;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.profile.application.error.ApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class FieldsTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void amountUsesPositiveDecimalAndSqlBounds() {
        for (String n : new String[] {"0", "-1", "0.001", "10000000000", "\"100\"", "null"})
            assertThatThrownBy(() -> Fields.amount(json.readTree("{\"amount\":" + n + "}")))
                    .isInstanceOf(ApiException.class);
        assertThat(Fields.amount(json.readTree("{\"amount\":9999999999.99}"))).isEqualByComparingTo("9999999999.99");
    }

    @Test
    void requiredNameCannotBeNull() {
        assertThatThrownBy(() -> Fields.required(json.readTree("{\"fullName\":null}"), "fullName", 150))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status).isEqualTo(422);
                    assertThat(e.field).isEqualTo("fullName");
                });
        assertThat(Fields.required(json.readTree("{\"fullName\":\" An \"}"), "fullName", 150))
                .isEqualTo("An");
    }

    @Test
    void yearsAndDatesRejectMalformedValues() {
        assertThatThrownBy(() -> Fields.year(json.readTree("{\"startYear\":0}"), "startYear"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Fields.date(json.readTree("{\"startDate\":\"2025-02-30\"}"), "startDate"))
                .isInstanceOf(ApiException.class);
        assertThat(Fields.date(json.readTree("{\"startDate\":null}"), "startDate"))
                .isNull();
    }
}
