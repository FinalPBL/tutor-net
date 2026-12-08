package com.tutornet.skill.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.skill.adapter.out.persistence.entity.GradeJpaEntity;
import com.tutornet.skill.adapter.out.persistence.repository.GradeSpringDataRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GradePersistenceAdapterPaginationTest {
    @Test
    void legacyCatalogQueryReturnsEntireUnpagedGradeList() {
        var repository = mock(GradeSpringDataRepository.class);
        var now = Instant.parse("2026-01-01T00:00:00Z");
        var first = new GradeJpaEntity(
                UUID.randomUUID(), "G1", "Grade 1", 1, com.tutornet.skill.domain.EntityStatus.ACTIVE, now, now);
        var second = new GradeJpaEntity(
                UUID.randomUUID(), "G2", "Grade 2", 2, com.tutornet.skill.domain.EntityStatus.ACTIVE, now, now);
        when(repository.findAllByOrderBySortOrderAscCodeAscIdAsc()).thenReturn(List.of(first, second));

        var rows = new GradePersistenceAdapter(repository).findAll(false);

        assertThat(rows).hasSize(2);
        verify(repository).findAllByOrderBySortOrderAscCodeAscIdAsc();
    }
}
