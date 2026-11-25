package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.TutorCapability;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for TutorCapability aggregate persistence.
 */
public interface TutorCapabilityRepositoryPort {

    TutorCapability save(TutorCapability capability);

    Optional<TutorCapability> findByTutorUserId(UUID tutorUserId);
}
