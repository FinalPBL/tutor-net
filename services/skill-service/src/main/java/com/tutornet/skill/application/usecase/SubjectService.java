package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.domain.Subject;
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
public class SubjectService implements SubjectServicePort {

    private final SubjectRepositoryPort repository;
    private final Clock clock;
    private final Optional<SkillEventPublisher> events;

    public SubjectService(SubjectRepositoryPort repository, Clock clock) {
        this(repository, clock, Optional.empty());
    }

    @Autowired
    public SubjectService(SubjectRepositoryPort repository, Clock clock, Optional<SkillEventPublisher> events) {
        this.repository = repository;
        this.clock = clock;
        this.events = events;
    }

    @Override
    @Transactional
    public Subject createSubject(String code, String name, String description) {
        if (repository.existsByCode(code)) {
            throw new ConflictException("Subject with code '" + code + "' already exists");
        }
        Instant now = Instant.now(clock);
        Subject subject = Subject.create(UUID.randomUUID(), code, name, description, now);
        Subject saved = repository.save(subject);
        events.ifPresent(
                e -> e.publish("skill.subject.created", saved.getId().toString(), Map.of("subjectId", saved.getId())));
        return saved;
    }

    @Override
    @Transactional
    public Subject updateSubject(UUID id, String name, String description, Boolean active) {
        Subject subject = getSubjectById(id);
        Instant now = Instant.now(clock);

        if (name != null || description != null) {
            String newName = name != null ? name : subject.getName();
            String newDesc = description != null ? description : subject.getDescription();
            subject.updateDetails(newName, newDesc, now);
        }

        if (active != null) {
            if (active) {
                subject.activate(now);
            } else {
                subject.deactivate(now);
            }
        }

        Subject saved = repository.save(subject);
        events.ifPresent(
                e -> e.publish("skill.subject.updated", saved.getId().toString(), Map.of("subjectId", saved.getId())));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Subject getSubjectById(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NoSuchElementException("Subject not found: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Subject> getSubjects(boolean activeOnly) {
        return repository.findAll(activeOnly);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Subject> getSubjects(boolean activeOnly, int page, int size) {
        PageBounds.validate(page, size);
        return repository.findAll(activeOnly, page, size);
    }
}
