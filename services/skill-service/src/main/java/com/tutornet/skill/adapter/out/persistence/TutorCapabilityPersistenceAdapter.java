package com.tutornet.skill.adapter.out.persistence;

import com.tutornet.skill.adapter.out.persistence.entity.TutorSkillJpaEntity;
import com.tutornet.skill.adapter.out.persistence.entity.TutorTeachingCapabilityJpaEntity;
import com.tutornet.skill.adapter.out.persistence.repository.TutorSkillSpringDataRepository;
import com.tutornet.skill.adapter.out.persistence.repository.TutorTeachingCapabilitySpringDataRepository;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TutorCapabilityPersistenceAdapter implements TutorCapabilityRepositoryPort {

    private final TutorTeachingCapabilitySpringDataRepository capabilityRepository;
    private final TutorSkillSpringDataRepository skillRepository;

    public TutorCapabilityPersistenceAdapter(
            TutorTeachingCapabilitySpringDataRepository capabilityRepository,
            TutorSkillSpringDataRepository skillRepository) {
        this.capabilityRepository = capabilityRepository;
        this.skillRepository = skillRepository;
    }

    @Override
    @Transactional
    public TutorCapability save(TutorCapability capability) {
        UUID tutorUserId = capability.getTutorUserId();
        Instant now = capability.getUpdatedAt() != null ? capability.getUpdatedAt() : Instant.now();

        // 1. Sync TeachingPairs
        capabilityRepository.deleteByTutorUserId(tutorUserId);
        capabilityRepository.flush();

        List<TutorTeachingCapabilityJpaEntity> capabilityEntities = capability.getTeachingPairs().stream()
                .map(pair -> new TutorTeachingCapabilityJpaEntity(
                        UUID.randomUUID(), tutorUserId, pair.getSubjectId(), pair.getGradeId(), now, now))
                .toList();
        capabilityRepository.saveAll(capabilityEntities);

        // 2. Sync Skills
        skillRepository.deleteByTutorUserId(tutorUserId);
        skillRepository.flush();

        List<TutorSkillJpaEntity> skillEntities = capability.getSkillIds().stream()
                .map(skillId -> new TutorSkillJpaEntity(UUID.randomUUID(), tutorUserId, skillId, now, now))
                .toList();
        skillRepository.saveAll(skillEntities);

        return capability;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TutorCapability> findByTutorUserId(UUID tutorUserId) {
        List<TutorTeachingCapabilityJpaEntity> capEntities = capabilityRepository.findByTutorUserId(tutorUserId);
        List<TutorSkillJpaEntity> skillEntities = skillRepository.findByTutorUserId(tutorUserId);

        if (capEntities.isEmpty() && skillEntities.isEmpty()) {
            return Optional.empty();
        }

        Set<TeachingPair> pairs = capEntities.stream()
                .map(e -> TeachingPair.of(e.getSubjectId(), e.getGradeId()))
                .collect(Collectors.toSet());

        Set<UUID> skills =
                skillEntities.stream().map(TutorSkillJpaEntity::getSkillId).collect(Collectors.toSet());

        // A tutor may have skills but no teaching pairs, so take the latest timestamp across both tables.
        Instant updatedAt = Stream.concat(
                        capEntities.stream().map(TutorTeachingCapabilityJpaEntity::getUpdatedAt),
                        skillEntities.stream().map(TutorSkillJpaEntity::getUpdatedAt))
                .max(Comparator.naturalOrder())
                .orElseThrow();

        return Optional.of(new TutorCapability(tutorUserId, pairs, skills, updatedAt));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutorCapability> findBySubjectId(UUID subjectId) {
        return capabilityRepository.findBySubjectId(subjectId).stream()
                .map(TutorTeachingCapabilityJpaEntity::getTutorUserId)
                .distinct()
                .map(this::findByTutorUserId)
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutorCapability> findByGradeId(UUID gradeId) {
        return capabilityRepository.findByGradeId(gradeId).stream()
                .map(TutorTeachingCapabilityJpaEntity::getTutorUserId)
                .distinct()
                .map(this::findByTutorUserId)
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutorCapability> findBySkillId(UUID skillId) {
        return skillRepository.findBySkillId(skillId).stream()
                .map(TutorSkillJpaEntity::getTutorUserId)
                .distinct()
                .map(this::findByTutorUserId)
                .flatMap(Optional::stream)
                .toList();
    }
}
