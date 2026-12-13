package com.tutornet.socialgraph.adapter.out.graph;

import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import java.net.URI;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Component
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class Neo4jSocialGraphProjectionAdapter implements SocialGraphProjectionRepository {
    // The counter update takes Neo4j's write lock before the revision comparison.
    private static final String REVISION_FENCE = """
            MERGE (f:SocialGraphProjectionFence {edgeKey: $edgeKey})
            ON CREATE SET f.revision = -1, f.lockVersion = 0
            SET f.lockVersion = coalesce(f.lockVersion, 0) + 1
            WITH f
            WHERE f.revision <= $revision
            SET f.revision = $revision
            WITH f
            """;

    private final RestClient client;
    private final Neo4jProjectionProperties properties;

    public Neo4jSocialGraphProjectionAdapter(RestClient client, Neo4jProjectionProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public void applyFollow(java.util.UUID followerUserId, java.util.UUID followedUserId, boolean exists, long revision) {
        String operation = exists
                ? """
                MERGE (a:User {userId: $first})
                MERGE (b:User {userId: $second})
                MERGE (a)-[r:FOLLOWS]->(b)
                """
                : """
                OPTIONAL MATCH (a:User {userId: $first})-[r:FOLLOWS]->(b:User {userId: $second})
                WITH f, collect(r) AS edges
                FOREACH (edge IN edges | DELETE edge)
                """;
        execute(
                REVISION_FENCE + operation,
                "FOLLOW:" + followerUserId + ":" + followedUserId,
                followerUserId.toString(),
                followedUserId.toString(),
                revision);
    }

    @Override
    public void applyConnection(java.util.UUID userAId, java.util.UUID userBId, boolean exists, long revision) {
        String operation = exists
                ? """
                MERGE (a:User {userId: $first})
                MERGE (b:User {userId: $second})
                MERGE (a)-[r:CONNECTED]-(b)
                """
                : """
                OPTIONAL MATCH (a:User {userId: $first})-[r:CONNECTED]-(b:User {userId: $second})
                WITH f, collect(r) AS edges
                FOREACH (edge IN edges | DELETE edge)
                """;
        execute(
                REVISION_FENCE + operation,
                "CONNECTION:" + userAId + ":" + userBId,
                userAId.toString(),
                userBId.toString(),
                revision);
    }

    private void execute(String statement, String edgeKey, String first, String second, long revision) {
        URI uri = URI.create(properties.endpoint().replaceAll("/$", "") + "/db/" + properties.database() + "/query/v2");
        JsonNode response = client.post()
                .uri(uri)
                .headers(headers -> headers.setBasicAuth(properties.username(), properties.password()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "statement",
                        statement,
                        "parameters",
                        Map.of(
                                "edgeKey", edgeKey,
                                "first", first,
                                "second", second,
                                "revision", revision)))
                .retrieve()
                .body(JsonNode.class);
        if (response == null
                || (response.has("errors") && response.get("errors").size() > 0)) {
            throw new IllegalStateException("Neo4j rejected a social graph projection event");
        }
    }
}
