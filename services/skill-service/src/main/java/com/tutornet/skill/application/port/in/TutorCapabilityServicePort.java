package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import java.util.Set;
import java.util.UUID;

public interface TutorCapabilityServicePort {

    TutorCapability declareTeachingPairs(UUID tutorUserId, Set<TeachingPair> pairs);

    TutorCapability declareSkills(UUID tutorUserId, Set<UUID> skillIds);

    TutorCapability getCapabilityByTutor(UUID tutorUserId);
}
