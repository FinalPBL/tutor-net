package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TutorCapabilityService implements TutorCapabilityServicePort {

    private final TutorCapabilityRepositoryPort capabilityRepository;
    private final SubjectRepositoryPort subjectRepository;
    private final GradeRepositoryPort gradeRepository;
    private final SkillRepositoryPort skillRepository;
    private final Clock clock;

    public TutorCapabilityService(
            TutorCapabilityRepositoryPort capabilityRepository,
            SubjectRepositoryPort subjectRepository,
            GradeRepositoryPort gradeRepository,
            SkillRepositoryPort skillRepository,
            Clock clock) {
        this.capabilityRepository = capabilityRepository;
        this.subjectRepository = subjectRepository;
        this.gradeRepository = gradeRepository;
        this.skillRepository = skillRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TutorCapability declareTeachingPairs(UUID tutorUserId, Set<TeachingPair> pairs) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }

        // Validate all subjects and grades exist
        if (pairs != null) {
            for (TeachingPair pair : pairs) {
                if (!subjectRepository.findById(pair.getSubjectId()).isPresent()) {
                    throw new NoSuchElementException("Subject not found: " + pair.getSubjectId());
                }
                if (!gradeRepository.findById(pair.getGradeId()).isPresent()) {
                    throw new NoSuchElementException("Grade not found: " + pair.getGradeId());
                }
            }
        }

        Instant now = Instant.now(clock);
        TutorCapability capability = capabilityRepository
                .findByTutorUserId(tutorUserId)
                .orElseGet(() -> TutorCapability.createEmpty(tutorUserId, now));

        capability.updateTeachingPairs(pairs != null ? pairs : Set.of(), now);
        return capabilityRepository.save(capability);
    }

    @Override
    @Transactional
    public TutorCapability declareSkills(UUID tutorUserId, Set<UUID> skillIds) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }

        // Validate all skills exist
        if (skillIds != null) {
            for (UUID skillId : skillIds) {
                if (!skillRepository.existsById(skillId)) {
                    throw new NoSuchElementException("Skill not found: " + skillId);
                }
            }
        }

        Instant now = Instant.now(clock);
        TutorCapability capability = capabilityRepository
                .findByTutorUserId(tutorUserId)
                .orElseGet(() -> TutorCapability.createEmpty(tutorUserId, now));

        capability.updateSkills(skillIds != null ? skillIds : Set.of(), now);
        return capabilityRepository.save(capability);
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
}
