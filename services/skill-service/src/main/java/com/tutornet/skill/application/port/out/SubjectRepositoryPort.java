package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.Subject;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for Subject persistence.
 */
public interface SubjectRepositoryPort {

    Subject save(Subject subject);

    Optional<Subject> findById(UUID id);

    Optional<Subject> findByCode(String code);

    default List<Subject> findAll(boolean activeOnly) {
        return findAll(activeOnly, 0, 20);
    }

    List<Subject> findAll(boolean activeOnly, int page, int size);

    boolean existsByCode(String code);
}
