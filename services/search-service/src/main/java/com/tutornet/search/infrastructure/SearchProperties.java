package com.tutornet.search.infrastructure;

import com.tutornet.search.domain.ProjectionSource;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("search")
public record SearchProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("http://localhost:9200") String elasticsearchUrl,
        @DefaultValue("") String elasticsearchApiKey,
        @DefaultValue("") String issuer,
        @DefaultValue("") String jwkSetUri,
        @DefaultValue("tutornet-api") String audience,
        List<String> operatorClientIds,
        Map<String, Endpoint> sources,
        @DefaultValue("false") boolean legacyProfileEnabled,
        @DefaultValue("") String profileUrl,
        @DefaultValue("") String profileToken,
        @DefaultValue("true") boolean workerEnabled,
        @DefaultValue("false") boolean legacySkillEnabled,
        @DefaultValue("") String skillUrl,
        @DefaultValue("") String skillToken,
        @DefaultValue("false") boolean legacyReputationEnabled,
        @DefaultValue("false") boolean legacyOpportunityEnabled) {
    public SearchProperties {
        operatorClientIds = operatorClientIds == null ? List.of() : List.copyOf(operatorClientIds);
        sources = sources == null ? Map.of() : Map.copyOf(sources);
    }

    /** Sources fed by owner-native events instead of versioned Search snapshots. */
    public Set<ProjectionSource> ownerSources() {
        var owned = EnumSet.noneOf(ProjectionSource.class);
        if (legacyProfileEnabled) owned.add(ProjectionSource.PROFILE);
        if (legacySkillEnabled) owned.add(ProjectionSource.SKILLS);
        if (legacyReputationEnabled) owned.add(ProjectionSource.REPUTATION);
        if (legacyOpportunityEnabled) owned.add(ProjectionSource.OPPORTUNITY);
        return Set.copyOf(owned);
    }

    public record Endpoint(String baseUrl, @DefaultValue("") String token) {}
}
