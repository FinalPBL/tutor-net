package com.tutornet.skill;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.tutornet.skill.application.port.in.GradeServicePort;
import com.tutornet.skill.application.port.in.SkillRelationshipServicePort;
import com.tutornet.skill.application.port.in.SkillServicePort;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort.WriteActor;
import com.tutornet.skill.domain.SkillRelationshipType;
import com.tutornet.skill.domain.TeachingPair;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** Exercises the real service, PostgreSQL outbox, Kafka publisher, and Kafka consumer. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "platform.messaging.kafka.enabled=true",
            "platform.messaging.outbox.poll-interval=200",
            "spring.kafka.properties.security.protocol=PLAINTEXT"
        })
class SkillKafkaIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private SubjectServicePort subjects;

    @Autowired
    private GradeServicePort grades;

    @Autowired
    private SkillServicePort skills;

    @Autowired
    private SkillRelationshipServicePort relationships;

    @Autowired
    private TutorCapabilityServicePort capabilities;

    @Test
    void allSkillEventTypesReachKafkaWithStableEnvelopeFields() {
        var subject = subjects.createSubject("MATH-" + UUID.randomUUID(), "Math", "Mathematics");
        var secondSubject = subjects.createSubject("SCI-" + UUID.randomUUID(), "Science", "Science");
        var grade = grades.createGrade("G-" + UUID.randomUUID(), "Grade 10");
        var skill = skills.createSkill("Algebra", "Algebra", Set.of(subject.getId()));
        var secondSkill = skills.createSkill("Geometry", "Geometry", Set.of(secondSubject.getId()));
        skills.updateSkill(skill.getId(), "Advanced Algebra", null, null, null);
        subjects.updateSubject(subject.getId(), "Mathematics", null, null);
        grades.updateGrade(grade.getId(), "Grade Ten", null, null);
        relationships.create(skill.getId(), secondSkill.getId(), SkillRelationshipType.RELATED);
        UUID tutor = UUID.randomUUID();
        var actor = new WriteActor(tutor.toString(), Set.of("ROLE_TUTOR"));
        capabilities.declareTeachingPairs(actor, tutor, Set.of(TeachingPair.of(subject.getId(), grade.getId())));
        capabilities.declareSkills(actor, tutor, Set.of(skill.getId()));
        skills.linkSubject(skill.getId(), secondSubject.getId());
        skills.unlinkSubject(skill.getId(), secondSubject.getId());

        List<ConsumerRecord<String, String>> records = records(13);
        assertThat(records).hasSize(13);
        assertThat(records).allSatisfy(record -> {
            assertThat(record.topic()).isEqualTo("skill.events");
            assertThat(record.key()).isNotBlank();
            assertThat((String) JsonPath.read(record.value(), "$.eventId")).isNotBlank();
            assertThat((Integer) JsonPath.read(record.value(), "$.eventVersion"))
                    .isEqualTo(1);
            assertThat((String) JsonPath.read(record.value(), "$.producer")).isEqualTo("skill-service");
        });
        assertThat(records.stream().map(r -> JsonPath.<String>read(r.value(), "$.eventType")))
                .containsExactlyInAnyOrder(
                        "skill.subject.created",
                        "skill.subject.created",
                        "skill.grade.created",
                        "skill.skill.created",
                        "skill.skill.created",
                        "skill.skill.updated",
                        "skill.subject.updated",
                        "skill.grade.updated",
                        "skill.relationship.created",
                        "skill.tutor.capability.updated",
                        "skill.tutor.skills.updated",
                        "skill.skill.updated",
                        "skill.skill.updated");
    }

    private static List<ConsumerRecord<String, String>> records(int expected) {
        try (var consumer = new KafkaConsumer<String, String>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        kafka.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        "skill-test-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest"),
                new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of("skill.events"));
            List<ConsumerRecord<String, String>> seen = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 30_000;
            while (seen.size() < expected && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(seen::add);
            }
            return seen;
        }
    }
}
