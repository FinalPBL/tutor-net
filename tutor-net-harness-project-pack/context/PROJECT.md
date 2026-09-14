# Tutor Net Backend — Project Context

Tutor Net Backend is a backend-only REST API.

## Product direction

Tutor Net is intended to become a focused social platform for tutors and learners,
with three initial authorization roles:

- ADMIN
- TUTOR
- LEARNER

The current project phase is deliberately narrow. Do not infer or implement
social-network business features before requirements are explicitly researched.

## Current implementation scope

The current bounded-context implementation is Identity & Access plus platform
foundation.

Identity & Access may include only the capabilities required for:

- User identity state
- Extensible authentication accounts/providers
- Password credentials for LOCAL authentication
- Roles
- Permissions
- User-role assignment
- Role-permission assignment
- Authentication sessions
- Access-token issuance/validation
- Refresh-token rotation
- Logout
- Logout-all
- Password change
- Security audit foundation

## Explicitly deferred

Do not create speculative modules, tables, APIs, or empty packages for:

- Tutor profile
- Learner profile
- Post
- Comment
- Follow
- Feed
- Booking
- Payment
- Notification
- Recommendation
- Neo4j
- AI/ML implementation
- Moderation
- i18n

Future capability is not permission to implement it now.

## Repository rule

The product repository must remain indistinguishable from a professionally
maintained non-AI repository.

AI operational material belongs to the external Harness project pack, not the
product repository.
