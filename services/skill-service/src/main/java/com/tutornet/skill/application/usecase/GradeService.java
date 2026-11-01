package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.GradeServicePort;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.domain.Grade;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GradeService implements GradeServicePort {

    private final GradeRepositoryPort repository;
    private final Clock clock;

    public GradeService(GradeRepositoryPort repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Grade createGrade(String code, String name) {
        if (repository.existsByCode(code)) {
            throw new ConflictException("Grade with code '" + code + "' already exists");
        }
        Instant now = Instant.now(clock);
        Grade grade = Grade.create(UUID.randomUUID(), code, name, now);
        return repository.save(grade);
    }

    @Override
    @Transactional
    public Grade updateGrade(UUID id, String name, Boolean active) {
        Grade grade = getGradeById(id);
        Instant now = Instant.now(clock);

        if (name != null) {
            grade.updateDetails(name, now);
        }

        if (active != null) {
            if (active) {
                grade.activate(now);
            } else {
                grade.deactivate(now);
            }
        }

        return repository.save(grade);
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
