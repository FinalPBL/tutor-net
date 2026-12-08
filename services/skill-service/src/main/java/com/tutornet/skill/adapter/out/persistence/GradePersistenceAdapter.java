package com.tutornet.skill.adapter.out.persistence;

import com.tutornet.skill.adapter.out.persistence.entity.GradeJpaEntity;
import com.tutornet.skill.adapter.out.persistence.mapper.GradePersistenceMapper;
import com.tutornet.skill.adapter.out.persistence.repository.GradeSpringDataRepository;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.usecase.PageBounds;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.domain.Grade;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class GradePersistenceAdapter implements GradeRepositoryPort {

    private final GradeSpringDataRepository repository;

    public GradePersistenceAdapter(GradeSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public Grade save(Grade grade) {
        GradeJpaEntity entity = GradePersistenceMapper.toJpaEntity(grade);
        GradeJpaEntity saved = repository.save(entity);
        return GradePersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Grade> findById(UUID id) {
        return repository.findById(id).map(GradePersistenceMapper::toDomain);
    }

    @Override
    public Optional<Grade> findByCode(String code) {
        return repository.findByCode(code.trim().toUpperCase()).map(GradePersistenceMapper::toDomain);
    }

    @Override
    public List<Grade> findAll(boolean activeOnly) {
        List<GradeJpaEntity> entities = activeOnly
                ? repository.findByStatusOrderBySortOrderAscCodeAscIdAsc(EntityStatus.ACTIVE)
                : repository.findAllByOrderBySortOrderAscCodeAscIdAsc();
        return entities.stream().map(GradePersistenceMapper::toDomain).toList();
    }

    @Override
    public List<Grade> findAll(boolean activeOnly, int page, int size) {
        PageBounds.validate(page, size);
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        List<GradeJpaEntity> entities = activeOnly
                ? repository.findByStatusOrderBySortOrderAscCodeAscIdAsc(EntityStatus.ACTIVE, pageable)
                : repository.findAllByOrderBySortOrderAscCodeAscIdAsc(pageable);
        return entities.stream().map(GradePersistenceMapper::toDomain).toList();
    }

    @Override
    public boolean existsByCode(String code) {
        return repository.existsByCode(code.trim().toUpperCase());
    }
}
