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
    void acceptsEveryTitleMarketplaceAcceptsAndShortensLongBios() {
        var title = "t".repeat(255);
        var open = new ProjectionData.Opportunity(
                "OPEN", title, ID, null, List.of(), List.of("ONLINE"), null, List.of(), Instant.now(), null);
        assertThat(open.title()).isEqualTo(title);
        assertThatThrownBy(() -> new ProjectionData.Opportunity(
                        "OPEN", title + "t", ID, null, List.of(), List.of(), null, List.of(), Instant.now(), null))
                .isInstanceOf(IllegalArgumentException.class);

        // Profile stores bio unbounded; a long one is cut at a code point, never split inside a surrogate pair.
        var bio = "a".repeat(1999) + "\uD83D\uDE00" + "tail";
        var profile = new ProjectionData.Profile(true, "Tutor", bio, List.of(), List.of(), List.of());
        assertThat(profile.bio()).isEqualTo("a".repeat(1999) + "\uD83D\uDE00");
        assertThat(profile.bio().codePointCount(0, profile.bio().length())).isEqualTo(2000);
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
    void codecAcceptsSkillProducerShapeWithIndependentSkillIds() throws Exception {
        var json = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        var codec = new ProjectionCodec(json);
        var id = UUID.fromString("00000000-0000-4000-8000-000000000001");
        var skillId = UUID.fromString("00000000-0000-4000-8000-000000000002");
        var decoded = codec.decode(ProjectionSource.SKILLS, json.readTree("""
            {
              "id":"00000000-0000-4000-8000-000000000001",
              "revision":7,
              "snapshot":{
                "capabilities":[{
                  "subjectId":"00000000-0000-4000-8000-000000000003",
                  "gradeIds":["00000000-0000-4000-8000-000000000004"]
                }],
                "skillIds":["00000000-0000-4000-8000-000000000002"]
              }
            }
            """));

        assertThat(decoded.id()).isEqualTo(id);
        assertThat(decoded.revision()).isEqualTo(7);
        var skills = (ProjectionData.Skills) decoded.snapshot();
        assertThat(skills.skillIds()).containsExactly(skillId);
        assertThat(skills.capabilities()).hasSize(1);
        assertThat(skills.capabilities().getFirst().skillIds()).isEmpty();
    }

    @Test
    void codecAcceptsLegacySkillsWithoutTopLevelSkillIds() throws Exception {
        var json = JsonMapper.builder().build();
        var codec = new ProjectionCodec(json);
        var decoded = codec.decode(ProjectionSource.SKILLS, json.readTree("""
            {"id":"00000000-0000-4000-8000-000000000001","revision":1,"snapshot":{"capabilities":[]}}
            """));

        assertThat(((ProjectionData.Skills) decoded.snapshot()).skillIds()).isEmpty();
    }

    @Test
    void windowRequiresAnIncreasingInterval() {
        assertThatThrownBy(() -> new ProjectionData.Window(Instant.EPOCH, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
