package com.tutornet.socialgraph.adapter.out.graph;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("social-graph.neo4j")
public record Neo4jProjectionProperties(String endpoint, String database, String username, String password) {}
