package com.tutornet.socialgraph.application.port.in;

import java.util.List;
import java.util.UUID;

public interface SuggestionsPort {
    List<Suggestion> suggest(UUID viewer);

    record Suggestion(UUID userId, String fullName, String avatarUrl, String role, long mutualFollowing) {}
}
