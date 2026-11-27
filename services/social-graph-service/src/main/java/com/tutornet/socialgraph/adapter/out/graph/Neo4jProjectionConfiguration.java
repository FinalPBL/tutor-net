package com.tutornet.socialgraph.adapter.out.graph;

import com.tutornet.socialgraph.platform.web.error.ConfigurationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(Neo4jProjectionProperties.class)
public class Neo4jProjectionConfiguration {
    public Neo4jProjectionConfiguration(
            Neo4jProjectionProperties properties,
            @org.springframework.beans.factory.annotation.Value("${platform.messaging.inbox.enabled:false}")
                    boolean inbox,
            @org.springframework.beans.factory.annotation.Value("${platform.messaging.kafka.enabled:false}")
                    boolean kafka) {
        if (!inbox || !kafka) {
            throw new ConfigurationException("Neo4j projection requires Kafka and Inbox");
        }
        if (blank(properties.endpoint())
                || blank(properties.database())
                || blank(properties.username())
                || blank(properties.password())) {
            throw new ConfigurationException(
                    "social-graph.neo4j endpoint, database, username, and password are required when enabled");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
