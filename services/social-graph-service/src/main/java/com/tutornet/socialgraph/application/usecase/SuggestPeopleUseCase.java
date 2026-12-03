package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.SuggestionsPort;
import com.tutornet.socialgraph.application.port.out.SuggestionCandidates;
import com.tutornet.socialgraph.application.port.out.SuggestionCandidates.Candidate;
import com.tutornet.socialgraph.application.port.out.VisibleProfiles;
import com.tutornet.socialgraph.application.port.out.VisibleProfiles.ProfileCard;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class SuggestPeopleUseCase implements SuggestionsPort {
    private final SuggestionCandidates graph;
    private final VisibleProfiles profiles;

    public SuggestPeopleUseCase(SuggestionCandidates graph, VisibleProfiles profiles) {
        this.graph = graph;
        this.profiles = profiles;
    }

    @Override
    public List<Suggestion> suggest(UUID viewer) {
        var candidates = graph.twoHop(viewer, 30);
        if (candidates.isEmpty()) return List.of();
        var visible = profiles.lookup(candidates.stream().map(Candidate::userId).toList()).stream()
                .collect(Collectors.toMap(ProfileCard::userId, Function.identity()));
        return candidates.stream()
                .flatMap(candidate -> {
                    var card = visible.get(candidate.userId());
                    return card == null
                            ? Stream.empty()
                            : Stream.of(new Suggestion(
                                    card.userId(),
                                    card.fullName(),
                                    card.avatarUrl(),
                                    card.role(),
                                    candidate.mutualFollowing()));
                })
                .limit(10)
                .toList();
    }
}
