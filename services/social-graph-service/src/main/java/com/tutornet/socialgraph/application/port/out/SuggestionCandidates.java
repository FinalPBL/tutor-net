package com.tutornet.socialgraph.application.port.out;

import java.util.List;
import java.util.UUID;

public interface SuggestionCandidates {
    List<Candidate> twoHop(UUID viewer, int limit);

    record Candidate(UUID userId, long mutualFollowing) {}
}
