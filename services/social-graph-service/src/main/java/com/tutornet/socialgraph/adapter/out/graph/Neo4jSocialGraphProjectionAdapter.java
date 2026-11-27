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
    private final RestClient client;
    private final Neo4jProjectionProperties properties;

    public Neo4jSocialGraphProjectionAdapter(RestClient client, Neo4jProjectionProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public void applyFollow(java.util.UUID followerUserId, java.util.UUID followedUserId, boolean exists) {
        String statement = exists
                ? "MERGE (a:User {userId: $first}) MERGE (b:User {userId: $second}) MERGE (a)-[r:FOLLOWS]->(b)"
                : "MATCH (a:User {userId: $first})-[r:FOLLOWS]->(b:User {userId: $second}) DELETE r";
        execute(statement, followerUserId.toString(), followedUserId.toString());
    }

    @Override
    public void applyConnection(java.util.UUID userAId, java.util.UUID userBId, boolean exists) {
        String statement = exists
                ? "MERGE (a:User {userId: $first}) MERGE (b:User {userId: $second}) MERGE (a)-[r:CONNECTED]-(b)"
                : "MATCH (a:User {userId: $first})-[r:CONNECTED]-(b:User {userId: $second}) DELETE r";
        execute(statement, userAId.toString(), userBId.toString());
    }

    private void execute(String statement, String first, String second) {
        URI uri = URI.create(properties.endpoint().replaceAll("/$", "") + "/db/" + properties.database() + "/query/v2");
        JsonNode response = client.post()
                .uri(uri)
                .headers(headers -> headers.setBasicAuth(properties.username(), properties.password()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("statement", statement, "parameters", Map.of("first", first, "second", second)))
                .retrieve()
                .body(JsonNode.class);
        if (response == null
                || (response.has("errors") && response.get("errors").size() > 0)) {
            throw new IllegalStateException("Neo4j rejected a social graph projection event");
        }
    }
}
