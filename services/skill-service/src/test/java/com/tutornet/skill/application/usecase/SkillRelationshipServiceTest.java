package com.tutornet.skill.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.out.SkillRelationshipRepositoryPort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.domain.SkillRelationship;
import com.tutornet.skill.domain.SkillRelationshipType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SkillRelationshipServiceTest {
    @Mock
    private SkillRelationshipRepositoryPort relationshipRepository;

    @Mock
    private SkillRepositoryPort skillRepository;

    @Test
    void rejectsHierarchicalCycle() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        when(skillRepository.existsById(any())).thenReturn(true);
        when(relationshipRepository.exists(a, b, SkillRelationshipType.PREREQUISITE.name()))
                .thenReturn(false);
        when(relationshipRepository.findHierarchical())
                .thenReturn(List.of(
                        SkillRelationship.create(b, c, SkillRelationshipType.SUBSKILL, now),
                        SkillRelationship.create(c, a, SkillRelationshipType.PREREQUISITE, now)));

        SkillRelationshipService service =
                new SkillRelationshipService(relationshipRepository, skillRepository, Clock.fixed(now, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.create(a, b, SkillRelationshipType.PREREQUISITE))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cycle");
    }
}
