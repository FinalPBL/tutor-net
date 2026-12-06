# Social Graph v1

The service implements FR-12, BR-06–08 and AC-06. Its directional follow events support FR-16,
and its authoritative Connection query supports the Social Graph portion of FR-14.

- PostgreSQL owns `follows` and `connections`. Flyway V2 follows the supplied Social Graph SQL,
  with CHECK constraints for self-follow and canonical pairs. User UUIDs are logical references.
  The template's `platform_outbox_event` replaces the design's illustrative `outbox_events` table.
- A transaction locks the canonical pair, mutates the directional edge, derives mutual Connection,
  and enqueues events. Repeated PUT or DELETE produces no extra events when the edge is unchanged.
  Accepting a Marketplace Offer remains an independent workflow.
- Public commands use Identity JWT/JWKS and a UUID subject. A syntactically valid target UUID is
  accepted without an Identity lookup. The internal REST query reads PostgreSQL and requires
  `social-graph.connection.read`. The test provides a scoped JWT; issuing a Messaging service JWT
  is a separate integration.
- Authenticated self-scoped reads expose `GET /api/v1/me/followers`,
  `GET /api/v1/me/following`, and `GET /api/v1/me/connections`. Each accepts zero-based `page`
  and bounded `size` (1–100), returns UUID `items`, `page`, `size`, and `hasNext`, and derives
  the owner from the JWT subject; callers cannot select another user's graph.
- Kafka and Outbox are enabled for the service. Neo4j is off by default and enables Inbox by default
  when enabled. Set `NEO4J_PROJECTION_ENABLED=true`, `NEO4J_HTTP_ENDPOINT`, `NEO4J_DATABASE`,
  `NEO4J_USERNAME` and `NEO4J_PASSWORD` to opt in. Before enabling the consumer, create the
  Neo4j constraint `CREATE CONSTRAINT social_graph_user_id IF NOT EXISTS FOR (u:User) REQUIRE u.userId IS UNIQUE`.
  Inbox deduplicates replay of the same event ID. Each newly processed event reconciles the
  affected edge from current PostgreSQL state, holding the same pair lock as follow commands
  through the Neo4j write. This handles distinct events delivered out of order. A full rebuild or
  repair of edges with no subsequent event remains open.

[OpenAPI](../../../../contracts/openapi/social-graph-service-v1.yaml) ·
[Kafka contract](../../../../contracts/events/social-graph-events-v1.md)

## Integration check

With Java 21 and a running Docker Linux engine, build Feed first and pass its executable JAR
to Social Graph's Maven Wrapper from the corresponding service directories:

```powershell
.\mvnw.cmd -B -ntp -DskipTests package
# From services/social-graph-service:
.\mvnw.cmd -U -B -ntp '-Dfeed.jar=../feed-service/target/feed-service-0.1.0-SNAPSHOT.jar' clean verify
```

`SocialGraphFeedIT` starts the actual Feed JAR, separate PostgreSQL databases, Kafka and a test
JWKS endpoint. It checks authorization, mutual Connection, follow/unfollow ordering in Feed,
and replay of the original create event after deletion. Failsafe reports are under `target/failsafe-reports`.
