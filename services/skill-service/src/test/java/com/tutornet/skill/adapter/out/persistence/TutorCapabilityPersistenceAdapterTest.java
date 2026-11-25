package com.tutornet.skill.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.skill.adapter.out.persistence.entity.TutorSkillJpaEntity;
import com.tutornet.skill.adapter.out.persistence.repository.TutorSkillSpringDataRepository;
import com.tutornet.skill.adapter.out.persistence.repository.TutorTeachingCapabilitySpringDataRepository;
import com.tutornet.skill.domain.TutorCapability;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TutorCapabilityPersistenceAdapterTest {

    @Test
    void skillsOnlyTutorKeepsStoredUpdatedAt() {
        UUID tutorId = UUID.randomUUID();
        Instant stored = Instant.parse("2026-10-07T12:00:00Z");
        TutorTeachingCapabilitySpringDataRepository pairs = mock(TutorTeachingCapabilitySpringDataRepository.class);
        TutorSkillSpringDataRepository skills = mock(TutorSkillSpringDataRepository.class);
        when(pairs.findByTutorUserId(tutorId)).thenReturn(List.of());
        when(skills.findByTutorUserId(tutorId))
                .thenReturn(List.of(
                        new TutorSkillJpaEntity(UUID.randomUUID(), tutorId, UUID.randomUUID(), stored, stored)));

        TutorCapability capability = new TutorCapabilityPersistenceAdapter(pairs, skills)
                .findByTutorUserId(tutorId)
                .orElseThrow();

        assertThat(capability.getUpdatedAt()).isEqualTo(stored);
    }
}
