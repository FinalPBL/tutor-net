# Social Feed integration

The social network requirements FR-12, FR-13 and FR-16 and the service-call matrix in FormatTutornet
put Feed projection updates behind Kafka. Feed serves reads from its own PostgreSQL.

| Producer | Topic | Result in Feed |
| --- | --- | --- |
| Social Content | `social-content.events` | Card content, visibility and engagement totals |
| Social Graph | `social-graph.events.v1` | Directional follow projection for author priority |
| Profile | `profile.events.v1` | Author name and avatar on cards from `profile.changed` |

The three producers use their own transactional Outbox. The shared contracts specify versioned
events and logical Identity UUIDs. Feed's Inbox deduplicates repeated event IDs.
Profile enrichment currently applies to existing cards. A profile event delivered before the
author's first card may require a later profile update to populate it. Replaying the same ID does
not address newly delivered distinct events arriving out of order.

## Run the four-service test

Use a fresh checkout, Java 21, and the Docker Linux engine. From the repository root on Windows:

```powershell
.\scripts\verify-social-feed-integration.ps1
```

The runner builds Feed, Profile, and Social Content from source. Profile's Maven build generates
its protobuf sources using Docker. The Failsafe test starts Social Graph and the three executable
JARs with separate PostgreSQL containers and shared Kafka. Identity's JWKS, access-context and
provisioning contract are fixtures. The test covers text posts and Profile display name. Object
storage and avatar upload are outside this check.

The golden path calls real write APIs and waits for Feed's read API to show creation, edit,
like/comment totals, hide, restore and deletion. It completes Profile onboarding with a new name
and checks author enrichment. It checks directional follow and unfollow ranking, mutual Connection,
and consumption of a replayed Kafka offset. Results are in
`services/social-graph-service/target/failsafe-reports`.
