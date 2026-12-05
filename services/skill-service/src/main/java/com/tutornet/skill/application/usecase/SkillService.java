package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.port.in.SkillServicePort;
import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.Skill;
import java.time.Clock;
import java.time.Instant;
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
public class SkillService implements SkillServicePort {

    private final SkillRepositoryPort skillRepository;
    private final SubjectRepositoryPort subjectRepository;
    private final Clock clock;
    private final Optional<SkillEventPublisher> events;
    private final Optional<TutorCapabilityRepositoryPort> capabilities;

    public SkillService(SkillRepositoryPort skillRepository, SubjectRepositoryPort subjectRepository, Clock clock) {
        this(skillRepository, subjectRepository, clock, Optional.empty());
    }

    public SkillService(
            SkillRepositoryPort skillRepository,
            SubjectRepositoryPort subjectRepository,
            Clock clock,
            Optional<SkillEventPublisher> events) {
        this(skillRepository, subjectRepository, clock, events, Optional.empty());
    }

    @Autowired
    public SkillService(
            SkillRepositoryPort skillRepository,
            SubjectRepositoryPort subjectRepository,
            Clock clock,
            Optional<SkillEventPublisher> events,
            Optional<TutorCapabilityRepositoryPort> capabilities) {
        this.skillRepository = skillRepository;
        this.subjectRepository = subjectRepository;
        this.clock = clock;
        this.events = events;
        this.capabilities = capabilities;
    }

    @Override
    @Transactional
    public Skill createSkill(String name, String description, Set<UUID> subjectIds) {
        validateSubjectIds(subjectIds);
        Instant now = Instant.now(clock);
        Skill skill = Skill.create(UUID.randomUUID(), name, description, subjectIds, now);
        Skill saved = skillRepository.save(skill);
        events.ifPresent(
                e -> e.publish("skill.skill.created", saved.getId().toString(), Map.of("skillId", saved.getId())));
        return saved;
    }

    @Override
    @Transactional
    public Skill updateSkill(UUID id, String name, String description, Set<UUID> subjectIds, Boolean active) {
        Skill skill =
                skillRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Skill not found: " + id));

        Instant now = Instant.now(clock);
        if (name != null || description != null) {
            String newName = name != null ? name : skill.getName();
            String newDesc = description != null ? description : skill.getDescription();
            skill.updateDetails(newName, newDesc, now);
        }

        if (subjectIds != null) {
            validateSubjectIds(subjectIds);
            skill.updateSubjectIds(subjectIds, now);
        }

        if (active != null) {
            if (active) {
                skill.activate(now);
            } else {
                skill.deactivate(now);
            }
        }

        Skill saved = skillRepository.save(skill);
        events.ifPresent(
                e -> e.publish("skill.skill.updated", saved.getId().toString(), Map.of("skillId", saved.getId())));
        if (active != null) {
            capabilities.ifPresent(r -> r.findBySkillId(saved.getId())
                    .forEach(c -> events.ifPresent(e -> e.publishSearchSnapshot(c))));
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Skill getSkillById(UUID id) {
        return skillRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Skill not found: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Skill> getSkillsBySubject(UUID subjectId, boolean activeOnly) {
        return skillRepository.findBySubjectId(subjectId, activeOnly);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Skill> getSkills(boolean activeOnly) {
        return skillRepository.findAll(activeOnly);
    }

    @Override
    @Transactional
    public Skill linkSubject(UUID skillId, UUID subjectId) {
        Skill skill = getSkillById(skillId);
        validateSubjectIds(Set.of(subjectId));
        Set<UUID> subjects = new java.util.HashSet<>(skill.getSubjectIds());
        subjects.add(subjectId);
        return updateSkill(skillId, null, null, subjects, null);
    }

    @Override
    @Transactional
    public Skill unlinkSubject(UUID skillId, UUID subjectId) {
        Skill skill = getSkillById(skillId);
        Set<UUID> subjects = new java.util.HashSet<>(skill.getSubjectIds());
        subjects.remove(subjectId);
        return updateSkill(skillId, null, null, subjects, null);
    }

    private void validateSubjectIds(Set<UUID> subjectIds) {
        if (subjectIds != null) {
            for (UUID subjectId : subjectIds) {
                if (!subjectRepository.findById(subjectId).isPresent()) {
                    throw new NoSuchElementException("Subject not found: " + subjectId);
                }
            }
        }
    }
}
