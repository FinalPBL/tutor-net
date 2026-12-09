package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.SkillRelationshipServicePort;
import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.SkillRelationshipRepositoryPort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.domain.SkillRelationship;
import com.tutornet.skill.domain.SkillRelationshipType;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillRelationshipService implements SkillRelationshipServicePort {
    private final SkillRelationshipRepositoryPort repository;
    private final SkillRepositoryPort skillRepository;
    private final Clock clock;
    private final Optional<SkillEventPublisher> events;

    public SkillRelationshipService(
            SkillRelationshipRepositoryPort repository, SkillRepositoryPort skillRepository, Clock clock) {
        this(repository, skillRepository, clock, Optional.empty());
    }

    @Autowired
    public SkillRelationshipService(
            SkillRelationshipRepositoryPort repository,
            SkillRepositoryPort skillRepository,
            Clock clock,
            Optional<SkillEventPublisher> events) {
        this.repository = repository;
        this.skillRepository = skillRepository;
        this.clock = clock;
        this.events = events;
    }

    @Override
    @Transactional
    public SkillRelationship create(UUID sourceSkillId, UUID targetSkillId, SkillRelationshipType type) {
        requireSkill(sourceSkillId);
        requireSkill(targetSkillId);
        if (repository.exists(sourceSkillId, targetSkillId, type.name())) {
            throw new ConflictException("Skill relationship already exists");
        }
        if (type.isHierarchical() && reaches(targetSkillId, sourceSkillId, new HashSet<>())) {
            throw new ConflictException("Hierarchical skill relationship would create a cycle");
        }
        SkillRelationship saved =
                repository.save(SkillRelationship.create(sourceSkillId, targetSkillId, type, Instant.now(clock)));
        events.ifPresent(e -> e.publish(
                "skill.relationship.created",
                saved.getId().toString(),
                Map.of(
                        "relationshipId", saved.getId(),
                        "sourceSkillId", saved.getSourceSkillId(),
                        "targetSkillId", saved.getTargetSkillId(),
                        "relationshipType", saved.getRelationshipType())));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkillRelationship> findForSkill(UUID skillId, int page, int size) {
        PageBounds.validate(page, size);
        requireSkill(skillId);
        return repository.findBySkillId(skillId, page, size);
    }

    private boolean reaches(UUID current, UUID sought, Set<UUID> visited) {
        if (!visited.add(current)) return false;
        return repository.findHierarchical().stream()
                .filter(r -> r.getSourceSkillId().equals(current))
                .anyMatch(r -> r.getTargetSkillId().equals(sought) || reaches(r.getTargetSkillId(), sought, visited));
    }

    private void requireSkill(UUID id) {
        if (id == null || !skillRepository.existsById(id)) {
            throw new NoSuchElementException("Skill not found: " + id);
        }
    }
}
