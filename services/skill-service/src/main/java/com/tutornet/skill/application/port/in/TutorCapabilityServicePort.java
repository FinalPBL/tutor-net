package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import java.util.Set;
import java.util.UUID;

public interface TutorCapabilityServicePort {

    record WriteActor(String subject, Set<String> authorities) {
        public WriteActor {
            authorities = Set.copyOf(authorities);
        }
    }

    class WriteDeniedException extends RuntimeException {}

    TutorCapability declareTeachingPairs(WriteActor actor, UUID tutorUserId, Set<TeachingPair> pairs);

    TutorCapability declareSkills(WriteActor actor, UUID tutorUserId, Set<UUID> skillIds);

    TutorCapability adminDeclareTeachingPairs(WriteActor actor, UUID tutorUserId, Set<TeachingPair> pairs);

    TutorCapability adminDeclareSkills(WriteActor actor, UUID tutorUserId, Set<UUID> skillIds);

    TutorCapability getCapabilityByTutor(UUID tutorUserId);
}
