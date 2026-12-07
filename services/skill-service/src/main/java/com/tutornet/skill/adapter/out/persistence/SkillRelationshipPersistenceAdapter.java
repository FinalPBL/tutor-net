package com.tutornet.skill.adapter.out.persistence;

import com.tutornet.skill.adapter.out.persistence.entity.SkillRelationshipJpaEntity;
import com.tutornet.skill.adapter.out.persistence.repository.SkillRelationshipSpringDataRepository;
import com.tutornet.skill.application.port.out.SkillRelationshipRepositoryPort;
import com.tutornet.skill.application.usecase.PageBounds;
import com.tutornet.skill.domain.SkillRelationship;
import com.tutornet.skill.domain.SkillRelationshipType;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Component
public class SkillRelationshipPersistenceAdapter implements SkillRelationshipRepositoryPort {
    private final SkillRelationshipSpringDataRepository repository;

    public SkillRelationshipPersistenceAdapter(SkillRelationshipSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public SkillRelationship save(SkillRelationship r) {
        return toDomain(repository.save(new SkillRelationshipJpaEntity(
                r.getId(), r.getSourceSkillId(), r.getTargetSkillId(), r.getRelationshipType(), r.getCreatedAt())));
    }

    @Override
    public List<SkillRelationship> findBySkillId(UUID skillId, int page, int size) {
        PageBounds.validate(page, size);
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        return repository.findBySourceSkillIdOrTargetSkillId(skillId, skillId, pageable).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<SkillRelationship> findHierarchical() {
        return repository
                .findByRelationshipTypeIn(List.of(SkillRelationshipType.PREREQUISITE, SkillRelationshipType.SUBSKILL))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public boolean exists(UUID source, UUID target, String type) {
        return repository.existsBySourceSkillIdAndTargetSkillIdAndRelationshipType(
                source, target, SkillRelationshipType.valueOf(type));
    }

    private SkillRelationship toDomain(SkillRelationshipJpaEntity e) {
        return new SkillRelationship(
                e.getId(), e.getSourceSkillId(), e.getTargetSkillId(), e.getRelationshipType(), e.getCreatedAt());
    }
}
