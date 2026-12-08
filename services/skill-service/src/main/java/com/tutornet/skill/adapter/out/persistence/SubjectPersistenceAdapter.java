package com.tutornet.skill.adapter.out.persistence;

import com.tutornet.skill.adapter.out.persistence.entity.SubjectJpaEntity;
import com.tutornet.skill.adapter.out.persistence.mapper.SubjectPersistenceMapper;
import com.tutornet.skill.adapter.out.persistence.repository.SubjectSpringDataRepository;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.usecase.PageBounds;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.domain.Subject;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class SubjectPersistenceAdapter implements SubjectRepositoryPort {

    private final SubjectSpringDataRepository repository;

    public SubjectPersistenceAdapter(SubjectSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public Subject save(Subject subject) {
        SubjectJpaEntity entity = SubjectPersistenceMapper.toJpaEntity(subject);
        SubjectJpaEntity saved = repository.save(entity);
        return SubjectPersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Subject> findById(UUID id) {
        return repository.findById(id).map(SubjectPersistenceMapper::toDomain);
    }

    @Override
    public Optional<Subject> findByCode(String code) {
        return repository.findByCode(code.trim().toUpperCase()).map(SubjectPersistenceMapper::toDomain);
    }

    @Override
    public List<Subject> findAll(boolean activeOnly) {
        List<SubjectJpaEntity> entities =
                activeOnly ? repository.findByStatus(EntityStatus.ACTIVE) : repository.findAll();
        return entities.stream().map(SubjectPersistenceMapper::toDomain).toList();
    }

    @Override
    public List<Subject> findAll(boolean activeOnly, int page, int size) {
        PageBounds.validate(page, size);
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        List<SubjectJpaEntity> entities = activeOnly
                ? repository.findByStatus(EntityStatus.ACTIVE, pageable)
                : repository.findAll(pageable).getContent();
        return entities.stream().map(SubjectPersistenceMapper::toDomain).toList();
    }

    @Override
    public boolean existsByCode(String code) {
        return repository.existsByCode(code.trim().toUpperCase());
    }
}
