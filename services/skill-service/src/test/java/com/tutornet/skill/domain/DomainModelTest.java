package com.tutornet.skill.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Domain Model Unit Tests")
class DomainModelTest {

    private final Instant now = Instant.parse("2026-10-07T12:00:00Z");

    @Nested
    @DisplayName("Subject Invariant Tests")
    class SubjectTests {

        @Test
        @DisplayName("Valid Subject creation passes and normalizes code")
        void validSubjectCreation() {
            Subject subject = Subject.create(
                    UUID.randomUUID(), "math_advanced", "Toán học nâng cao", "Môn toán cho học sinh giỏi", now);
            assertThat(subject.getCode()).isEqualTo("MATH_ADVANCED");
            assertThat(subject.getName()).isEqualTo("Toán học nâng cao");
            assertThat(subject.getStatus()).isEqualTo(EntityStatus.ACTIVE);
            assertThat(subject.getCreatedAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("Invalid Subject code throws IllegalArgumentException")
        void invalidSubjectCode() {
            assertThatThrownBy(() -> Subject.create(UUID.randomUUID(), null, "Toán", null, now))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Subject.create(UUID.randomUUID(), "", "Toán", null, now))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Subject.create(UUID.randomUUID(), "M", "Toán", null, now)) // too short (<2)
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Subject deactivation and activation updates status")
        void activateAndDeactivate() {
            Subject subject = Subject.create(UUID.randomUUID(), "MATH", "Toán", null, now);
            Instant later = now.plusSeconds(3600);

            subject.deactivate(later);
            assertThat(subject.getStatus()).isEqualTo(EntityStatus.INACTIVE);
            assertThat(subject.getUpdatedAt()).isEqualTo(later);

            subject.activate(later.plusSeconds(3600));
            assertThat(subject.getStatus()).isEqualTo(EntityStatus.ACTIVE);
        }
    }

    @Nested
    @DisplayName("Grade Invariant Tests")
    class GradeTests {

        @Test
        @DisplayName("Valid Grade creation")
        void validGrade() {
            Grade grade = Grade.create(UUID.randomUUID(), "GRADE_10", "Lớp 10", now);
            assertThat(grade.getCode()).isEqualTo("GRADE_10");
            assertThat(grade.getName()).isEqualTo("Lớp 10");
            assertThat(grade.getStatus()).isEqualTo(EntityStatus.ACTIVE);
        }

        @Test
        @DisplayName("Invalid Grade code throws exception")
        void invalidGradeCode() {
            assertThatThrownBy(() -> Grade.create(UUID.randomUUID(), null, "Lớp 10", now))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Grade.create(UUID.randomUUID(), "G", "Lớp 10", now))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Skill Invariant Tests (Independent Competency)")
    class SkillTests {

        @Test
        @DisplayName("Valid Skill creation can link to multiple subjects")
        void validSkill() {
            UUID subjectId1 = UUID.randomUUID();
            UUID subjectId2 = UUID.randomUUID();
            Skill skill = Skill.create(
                    UUID.randomUUID(), "Python Programming", "Lập trình Python", Set.of(subjectId1, subjectId2), now);

            assertThat(skill.getName()).isEqualTo("Python Programming");
            assertThat(skill.getSubjectIds()).containsExactlyInAnyOrder(subjectId1, subjectId2);
            assertThat(skill.getStatus()).isEqualTo(EntityStatus.ACTIVE);
        }

        @Test
        @DisplayName("Valid Skill creation with no subjects (independent badge)")
        void standaloneSkill() {
            Skill skill = Skill.create(UUID.randomUUID(), "Dạy học sinh mất gốc", "Phương pháp sư phạm", Set.of(), now);

            assertThat(skill.getName()).isEqualTo("Dạy học sinh mất gốc");
            assertThat(skill.getSubjectIds()).isEmpty();
            assertThat(skill.getStatus()).isEqualTo(EntityStatus.ACTIVE);
        }
    }

    @Nested
    @DisplayName("TutorCapability Aggregate Tests")
    class TutorCapabilityTests {

        @Test
        @DisplayName("Tutor capability updates teaching pairs and skills")
        void updateTeachingPairsAndSkills() {
            UUID tutorId = UUID.randomUUID();
            TutorCapability capability = TutorCapability.createEmpty(tutorId, now);

            UUID subjectId = UUID.randomUUID();
            UUID gradeId = UUID.randomUUID();
            TeachingPair pair = TeachingPair.of(subjectId, gradeId);

            Instant updateTime = now.plusSeconds(100);
            capability.updateTeachingPairs(Set.of(pair), updateTime);

            UUID skillId = UUID.randomUUID();
            capability.updateSkills(Set.of(skillId), updateTime);

            assertThat(capability.getTutorUserId()).isEqualTo(tutorId);
            assertThat(capability.getTeachingPairs()).containsExactly(pair);
            assertThat(capability.getSkillIds()).containsExactly(skillId);
            assertThat(capability.getUpdatedAt()).isEqualTo(updateTime);
        }
    }
}
