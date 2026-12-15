package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.domain.Grade;
import com.tutornet.skill.domain.Skill;
import com.tutornet.skill.domain.Subject;
import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TutorCapabilityService implements TutorCapabilityServicePort {

    private final TutorCapabilityRepositoryPort capabilityRepository;
    private final SubjectRepositoryPort subjectRepository;
    private final GradeRepositoryPort gradeRepository;
    private final SkillRepositoryPort skillRepository;
    private final Clock clock;
    private final Optional<SkillEventPublisher> events;

    public TutorCapabilityService(
            TutorCapabilityRepositoryPort capabilityRepository,
            SubjectRepositoryPort subjectRepository,
            GradeRepositoryPort gradeRepository,
            SkillRepositoryPort skillRepository,
            Clock clock) {
        this(capabilityRepository, subjectRepository, gradeRepository, skillRepository, clock, Optional.empty());
    }

    @Autowired
    public TutorCapabilityService(
            TutorCapabilityRepositoryPort capabilityRepository,
            SubjectRepositoryPort subjectRepository,
            GradeRepositoryPort gradeRepository,
            SkillRepositoryPort skillRepository,
            Clock clock,
            Optional<SkillEventPublisher> events) {
        this.capabilityRepository = capabilityRepository;
        this.subjectRepository = subjectRepository;
        this.gradeRepository = gradeRepository;
        this.skillRepository = skillRepository;
        this.clock = clock;
        this.events = events;
    }

    @Override
    @Transactional
    public TutorCapability declareTeachingPairs(WriteActor actor, UUID tutorUserId, Set<TeachingPair> pairs) {
        requireOwner(actor, tutorUserId);
        return replaceTeachingPairs(tutorUserId, pairs);
    }

    @Override
    @Transactional
    public TutorCapability adminDeclareTeachingPairs(WriteActor actor, UUID tutorUserId, Set<TeachingPair> pairs) {
        requireRole(actor, "ROLE_ADMIN");
        return replaceTeachingPairs(tutorUserId, pairs);
    }

    private TutorCapability replaceTeachingPairs(UUID tutorUserId, Set<TeachingPair> pairs) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }

        // Validate all subjects and grades exist and are still offered
        if (pairs != null) {
            for (TeachingPair pair : pairs) {
                Subject subject = subjectRepository
                        .findById(pair.getSubjectId())
                        .orElseThrow(() -> new NoSuchElementException("Subject not found: " + pair.getSubjectId()));
                requireActive(subject.getStatus(), "Subject", subject.getId());
                Grade grade = gradeRepository
                        .findById(pair.getGradeId())
                        .orElseThrow(() -> new NoSuchElementException("Grade not found: " + pair.getGradeId()));
                requireActive(grade.getStatus(), "Grade", grade.getId());
            }
        }

        Instant now = Instant.now(clock);
        TutorCapability capability = capabilityRepository
                .findByTutorUserId(tutorUserId)
                .orElseGet(() -> TutorCapability.createEmpty(tutorUserId, now));

        capability.updateTeachingPairs(pairs != null ? pairs : Set.of(), now);
        TutorCapability saved = capabilityRepository.save(capability);
        events.ifPresent(e -> e.publish(
                "skill.tutor.capability.updated", tutorUserId.toString(), Map.of("tutorUserId", tutorUserId)));
        return saved;
    }

    @Override
    @Transactional
    public TutorCapability declareSkills(WriteActor actor, UUID tutorUserId, Set<UUID> skillIds) {
        requireOwner(actor, tutorUserId);
        return replaceSkills(tutorUserId, skillIds);
    }

    @Override
    @Transactional
    public TutorCapability adminDeclareSkills(WriteActor actor, UUID tutorUserId, Set<UUID> skillIds) {
        requireRole(actor, "ROLE_ADMIN");
        return replaceSkills(tutorUserId, skillIds);
    }

    private TutorCapability replaceSkills(UUID tutorUserId, Set<UUID> skillIds) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }

        // Validate all skills exist and are still offered
        if (skillIds != null) {
            for (UUID skillId : skillIds) {
                Skill skill = skillRepository
                        .findById(skillId)
                        .orElseThrow(() -> new NoSuchElementException("Skill not found: " + skillId));
                requireActive(skill.getStatus(), "Skill", skillId);
            }
        }

        Instant now = Instant.now(clock);
        TutorCapability capability = capabilityRepository
                .findByTutorUserId(tutorUserId)
                .orElseGet(() -> TutorCapability.createEmpty(tutorUserId, now));

        capability.updateSkills(skillIds != null ? skillIds : Set.of(), now);
        TutorCapability saved = capabilityRepository.save(capability);
        events.ifPresent(e ->
                e.publish("skill.tutor.skills.updated", tutorUserId.toString(), Map.of("tutorUserId", tutorUserId)));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public TutorCapability getCapabilityByTutor(UUID tutorUserId) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }
        return capabilityRepository
                .findByTutorUserId(tutorUserId)
                .orElseGet(() -> TutorCapability.createEmpty(tutorUserId, Instant.now(clock)));
    }

    private static void requireOwner(WriteActor actor, UUID tutorUserId) {
        requireRole(actor, "ROLE_TUTOR");
        if (tutorUserId == null || !tutorUserId.toString().equals(actor.subject())) {
            throw new WriteDeniedException();
        }
    }

    private static void requireRole(WriteActor actor, String role) {
        if (actor == null
                || actor.subject() == null
                || actor.subject().isBlank()
                || !actor.authorities().contains(role)) {
            throw new WriteDeniedException();
        }
    }

    private static void requireActive(EntityStatus status, String type, UUID id) {
        if (status != EntityStatus.ACTIVE) {
            throw new IllegalArgumentException(type + " is not active: " + id);
        }
    }
}
