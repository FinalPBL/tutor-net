package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.port.in.SkillServicePort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.domain.Skill;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillService implements SkillServicePort {

    private final SkillRepositoryPort skillRepository;
    private final SubjectRepositoryPort subjectRepository;
    private final Clock clock;

    public SkillService(SkillRepositoryPort skillRepository, SubjectRepositoryPort subjectRepository, Clock clock) {
        this.skillRepository = skillRepository;
        this.subjectRepository = subjectRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Skill createSkill(String name, String description, Set<UUID> subjectIds) {
        validateSubjectIds(subjectIds);
        Instant now = Instant.now(clock);
        Skill skill = Skill.create(UUID.randomUUID(), name, description, subjectIds, now);
        return skillRepository.save(skill);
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

        return skillRepository.save(skill);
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
