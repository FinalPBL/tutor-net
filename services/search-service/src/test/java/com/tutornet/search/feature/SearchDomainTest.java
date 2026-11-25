package com.tutornet.search.feature;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SearchDomainTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Test
    void privateProfileDiscardsAllPublicData() {
        var p = new ProjectionData.Profile(false, "Private name", "private", List.of(ID), List.of("ONLINE"), List.of());
        assertThat(p.fullName()).isNull();
        assertThat(p.areaIds()).isEmpty();
        assertThat(p.bio()).isNull();
    }

    @Test
    void closedOpportunityKeepsOnlyLifecycleState() {
        var p = new ProjectionData.Opportunity(
                "CLOSED", "secret", ID, ID, List.of(ID), List.of("ONLINE"), null, List.of(), Instant.now(), null);
        assertThat(p.title()).isNull();
        assertThat(p.subjectId()).isNull();
        assertThat(p.status()).isEqualTo("CLOSED");
    }

    @Test
    void ratesRejectNegativeExcessPrecisionAndWrongUnit() {
        assertThatThrownBy(() -> new ProjectionData.Rate(new BigDecimal("-1"), "VND", "HOUR"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionData.Rate(new BigDecimal("1.001"), "VND", "HOUR"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionData.Rate(BigDecimal.ONE, "VND", "DAY"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unratedIsDifferentFromZeroRating() {
        assertThat(new ProjectionData.Reputation(null, 0).averageRating()).isNull();
        assertThatThrownBy(() -> new ProjectionData.Reputation(BigDecimal.ZERO, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionData.Reputation(null, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionData.Reputation(BigDecimal.valueOf(6), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsCrossSourceFragmentsAndNonpositiveRevision() {
        var snapshot = new ProjectionData.Skills(List.of());
        assertThatThrownBy(() -> new ProjectionChange(ID, ProjectionSource.PROFILE, 1, snapshot))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionChange(ID, ProjectionSource.SKILLS, 0, snapshot))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codecDoesNotTreatMissingVisibilityOrCountAsSafeDefaults() throws Exception {
        var json = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        var codec = new ProjectionCodec(json);
        assertThatThrownBy(() -> codec.decode(ProjectionSource.PROFILE, json.readTree("""
            {"id":"00000000-0000-4000-8000-000000000001","revision":1,"snapshot":{}}
            """)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.decode(ProjectionSource.REPUTATION, json.readTree("""
            {"id":"00000000-0000-4000-8000-000000000001","revision":1,"snapshot":{"averageRating":null}}
            """)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codecRejectsPrivateFieldsAndFractionalRevision() throws Exception {
        var json = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        var codec = new ProjectionCodec(json);
        assertThatThrownBy(() -> codec.decode(ProjectionSource.PROFILE, json.readTree("""
            {"id":"00000000-0000-4000-8000-000000000001","revision":1,"snapshot":{"visible":false,"email":"private@example.test"}}
            """)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.decode(ProjectionSource.SKILLS, json.readTree("""
            {"id":"00000000-0000-4000-8000-000000000001","revision":1.5,"snapshot":{"capabilities":[]}}
            """)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void windowRequiresAnIncreasingInterval() {
        assertThatThrownBy(() -> new ProjectionData.Window(Instant.EPOCH, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
