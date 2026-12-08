package com.tutornet.skill.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.skill.adapter.out.persistence.repository.SubjectSpringDataRepository;
import com.tutornet.skill.domain.EntityStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

class SubjectPersistenceAdapterPaginationTest {
    @Test
    void legacyCatalogQueryReturnsEntireUnpagedSubjectList() {
        var repository = mock(SubjectSpringDataRepository.class);
        var now = java.time.Instant.parse("2026-01-01T00:00:00Z");
        var first = new com.tutornet.skill.adapter.out.persistence.entity.SubjectJpaEntity(
                java.util.UUID.randomUUID(), "MATH", "Math", null, EntityStatus.ACTIVE, now, now);
        var second = new com.tutornet.skill.adapter.out.persistence.entity.SubjectJpaEntity(
                java.util.UUID.randomUUID(), "SCI", "Science", null, EntityStatus.ACTIVE, now, now);
        when(repository.findAll()).thenReturn(List.of(first, second));

        var rows = new SubjectPersistenceAdapter(repository).findAll(false);

        assertThat(rows).hasSize(2);
        verify(repository).findAll();
    }

    @Test
    void catalogPageIsAppliedByTheRepositoryWithStableIdOrder() {
        var repository = mock(SubjectSpringDataRepository.class);
        when(repository.findByStatus(eq(EntityStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(List.of());

        var rows = new SubjectPersistenceAdapter(repository).findAll(true, 3, 40);

        assertThat(rows).isEmpty();
        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByStatus(eq(EntityStatus.ACTIVE), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(3);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(40);
        assertThat(pageable.getValue().getSort().getOrderFor("id")).isNotNull();
    }
}
