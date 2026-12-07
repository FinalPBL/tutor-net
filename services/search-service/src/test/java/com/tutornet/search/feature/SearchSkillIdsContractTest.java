package com.tutornet.search.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.domain.ProjectionData;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class SearchSkillIdsContractTest {
    private static final UUID SUBJECT = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID CAPABILITY_SKILL = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID OWNER_SKILL = UUID.fromString("00000000-0000-4000-8000-000000000003");

    @Test
    void preservesIndependentOwnerSkillIdsAndLegacyCapabilitySkillIds() {
        var capability = new ProjectionData.Capability(SUBJECT, List.of(), List.of(CAPABILITY_SKILL));
        var legacy = new ProjectionData.Skills(List.of(capability));
        var current = new ProjectionData.Skills(List.of(capability), List.of(OWNER_SKILL));
        JsonNode serialized = new ObjectMapper().valueToTree(current);

        assertThat(legacy.skillIds()).isEmpty();
        assertThat(serialized.path("skillIds").get(0).asText()).isEqualTo(OWNER_SKILL.toString());
        assertThat(serialized
                        .path("capabilities")
                        .get(0)
                        .path("skillIds")
                        .get(0)
                        .asText())
                .isEqualTo(CAPABILITY_SKILL.toString());
    }

    @Test
    void declaresBothSkillIdFieldsAsKeywordsInTheStrictTutorMapping() throws Exception {
        JsonNode mapping;
        try (var stream = new ClassPathResource("search/tutors-v1.json").getInputStream()) {
            mapping = new ObjectMapper().readTree(stream).path("mappings");
        }

        assertThat(mapping.path("dynamic").asText()).isEqualTo("strict");
        var skills = mapping.path("properties").path("skills").path("properties");
        assertThat(skills.path("skillIds").path("type").asText()).isEqualTo("keyword");
        assertThat(skills.path("capabilities")
                        .path("properties")
                        .path("skillIds")
                        .path("type")
                        .asText())
                .isEqualTo("keyword");
    }
}
