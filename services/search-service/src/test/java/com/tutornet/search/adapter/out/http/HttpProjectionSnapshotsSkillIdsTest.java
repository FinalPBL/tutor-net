package com.tutornet.search.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.domain.ProjectionSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpProjectionSnapshotsSkillIdsTest {
    private static final UUID TUTOR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID SUBJECT = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID OWNER_SKILL = UUID.fromString("00000000-0000-4000-8000-000000000003");

    @Test
    void readsOwnerSkillIdsSeparatelyFromTeachingPairs() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var endpoint = new HttpProjectionSnapshots.Endpoint("http://localhost", "test-skill-token");
        var snapshots = new HttpProjectionSnapshots(
                builder.build(), json, new ProjectionCodec(json), Map.of(), null, endpoint);

        server.expect(requestTo("http://localhost/api/v1/tutors/" + TUTOR + "/capability"))
                .andExpect(header("Authorization", "Bearer test-skill-token"))
                .andRespond(withSuccess(
                        """
                        {"tutorUserId":"%s","teachingPairs":[{"subjectId":"%s","gradeId":"%s"}],"skillIds":["%s"]}
                        """.formatted(TUTOR, SUBJECT, UUID.fromString("00000000-0000-4000-8000-000000000004"), OWNER_SKILL),
                        MediaType.APPLICATION_JSON));

        var skills = snapshots.skills(TUTOR);

        assertThat(skills.skillIds()).containsExactly(OWNER_SKILL);
        assertThat(skills.capabilities()).singleElement().satisfies(capability -> {
            assertThat(capability.subjectId()).isEqualTo(SUBJECT);
            assertThat(capability.skillIds()).isEmpty();
        });
        server.verify();
    }
}
