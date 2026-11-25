package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.Grade;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for Grade persistence.
 */
public interface GradeRepositoryPort {

    Grade save(Grade grade);

    Optional<Grade> findById(UUID id);

    Optional<Grade> findByCode(String code);

    List<Grade> findAll(boolean activeOnly);

    boolean existsByCode(String code);
}
