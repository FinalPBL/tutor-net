package com.tutornet.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class SocialGraphOpenApiContractTest {
    @Test
    void relationshipQueriesAreTopLevelOpenApiPaths() throws Exception {
        String yaml = Files.readString(Path.of("../../contracts/openapi/social-graph-service-v1.yaml"));
        Map<String, Object> document = new Yaml().load(yaml);
        Map<String, Object> paths = (Map<String, Object>) document.get("paths");

        assertThat(paths)
                .containsKeys(
                        "/api/v1/me/followers",
                        "/api/v1/me/following",
                        "/api/v1/me/connections",
                        "/api/v1/me/following/{userId}");
        assertThat(paths.get("/api/v1/me/following/{userId}")).isInstanceOf(Map.class);
        Set<String> operations = ((Map<?, ?>) paths.get("/api/v1/me/following/{userId}"))
                .keySet().stream().map(Object::toString).collect(Collectors.toSet());
        assertThat(operations).contains("put", "delete");
    }
}
