package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.GradeServicePort;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.Grade;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GradeService implements GradeServicePort {

    private final GradeRepositoryPort repository;
    private final Clock clock;
    private final Optional<SkillEventPublisher> events;
    private final Optional<TutorCapabilityRepositoryPort> capabilities;

    public GradeService(GradeRepositoryPort repository, Clock clock) {
        this(repository, clock, Optional.empty());
    }

    public GradeService(GradeRepositoryPort repository, Clock clock, Optional<SkillEventPublisher> events) {
        this(repository, clock, events, Optional.empty());
    }

    @Autowired
    public GradeService(GradeRepositoryPort repository, Clock clock, Optional<SkillEventPublisher> events,
            Optional<TutorCapabilityRepositoryPort> capabilities) {
        this.repository = repository;
        this.clock = clock;
        this.events = events;
        this.capabilities = capabilities;
    }

    @Override
    @Transactional
    public Grade createGrade(String code, String name) {
        return createGrade(code, name, 0);
    }

    @Override
    @Transactional
    public Grade createGrade(String code, String name, Integer sortOrder) {
        if (repository.existsByCode(code)) {
            throw new ConflictException("Grade with code '" + code + "' already exists");
        }
        Instant now = Instant.now(clock);
        Grade grade = Grade.create(UUID.randomUUID(), code, name, sortOrder == null ? 0 : sortOrder, now);
        Grade saved = repository.save(grade);
        events.ifPresent(
                e -> e.publish("skill.grade.created", saved.getId().toString(), Map.of("gradeId", saved.getId())));
        return saved;
    }

    @Override
    @Transactional
    public Grade updateGrade(UUID id, String name, Boolean active) {
        return updateGrade(id, name, null, active);
    }

    @Override
    @Transactional
    public Grade updateGrade(UUID id, String name, Integer sortOrder, Boolean active) {
        Grade grade = getGradeById(id);
        Instant now = Instant.now(clock);

        if (name != null) {
            grade.updateDetails(name, now);
        }

        grade.updateSortOrder(sortOrder, now);

        if (active != null) {
            if (active) {
                grade.activate(now);
            } else {
                grade.deactivate(now);
            }
        }

        Grade saved = repository.save(grade);
        events.ifPresent(
                e -> e.publish("skill.grade.updated", saved.getId().toString(), Map.of("gradeId", saved.getId())));
        if (active != null) {
            capabilities.ifPresent(r -> r.findByGradeId(saved.getId())
                    .forEach(c -> events.ifPresent(e -> e.publishSearchSnapshot(c))));
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Grade getGradeById(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NoSuchElementException("Grade not found: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Grade> getGrades(boolean activeOnly) {
        return repository.findAll(activeOnly);
    }
}
