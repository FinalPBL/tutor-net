package com.tutornet.search.infrastructure;

import java.util.List;
import java.util.Map;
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
        @DefaultValue("true") boolean workerEnabled) {
    public SearchProperties {
        operatorClientIds = operatorClientIds == null ? List.of() : List.copyOf(operatorClientIds);
        sources = sources == null ? Map.of() : Map.copyOf(sources);
    }

    public record Endpoint(String baseUrl, @DefaultValue("") String token) {}
}
