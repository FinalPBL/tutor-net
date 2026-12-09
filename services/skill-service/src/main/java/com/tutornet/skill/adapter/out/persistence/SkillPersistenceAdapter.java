package com.tutornet.skill.adapter.out.persistence;

import com.tutornet.skill.adapter.out.persistence.entity.SkillJpaEntity;
import com.tutornet.skill.adapter.out.persistence.mapper.SkillPersistenceMapper;
import com.tutornet.skill.adapter.out.persistence.repository.SkillSpringDataRepository;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.usecase.PageBounds;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.domain.Skill;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class SkillPersistenceAdapter implements SkillRepositoryPort {

    private final SkillSpringDataRepository repository;

    public SkillPersistenceAdapter(SkillSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public Skill save(Skill skill) {
        SkillJpaEntity entity = SkillPersistenceMapper.toJpaEntity(skill);
        SkillJpaEntity saved = repository.save(entity);
        return SkillPersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Skill> findById(UUID id) {
        return repository.findById(id).map(SkillPersistenceMapper::toDomain);
    }

    @Override
    public List<Skill> findBySubjectId(UUID subjectId, boolean activeOnly, int page, int size) {
        PageBounds.validate(page, size);
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        List<SkillJpaEntity> entities = activeOnly
                ? repository.findBySubjectIdAndStatus(subjectId, EntityStatus.ACTIVE, pageable)
                : repository.findBySubjectId(subjectId, pageable);
        return entities.stream().map(SkillPersistenceMapper::toDomain).toList();
    }

    @Override
    public List<Skill> findAll(boolean activeOnly, int page, int size) {
        PageBounds.validate(page, size);
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        List<SkillJpaEntity> entities = activeOnly
                ? repository.findByStatus(EntityStatus.ACTIVE, pageable)
                : repository.findAll(pageable).getContent();
        return entities.stream().map(SkillPersistenceMapper::toDomain).toList();
    }

    @Override
    public boolean existsById(UUID id) {
        return repository.existsById(id);
    }
}
