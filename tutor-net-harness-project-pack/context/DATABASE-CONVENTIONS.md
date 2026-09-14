# Tutor Net Backend — Database Conventions

## Source of truth

PostgreSQL is the primary business source of truth.

Redis is supporting infrastructure and must not silently become the authoritative
store for business state.

## Schema changes

All PostgreSQL schema changes go through Flyway.

Production must not use Hibernate schema mutation such as:

    ddl-auto=update
    ddl-auto=create
    ddl-auto=create-drop

Migration files become immutable after release. Correct mistakes with a new
migration.

## Current database scope

Only Identity & Access schema is currently justified.

Expected conceptual tables:

- users
- accounts
- password_credentials
- roles
- permissions
- user_roles
- role_permissions
- auth_sessions

Do not create social/learning/recommendation tables until their business
requirements are explicitly researched.

## Integrity

Use database constraints where appropriate:

- primary keys
- foreign keys
- unique constraints
- check constraints

Application validation does not replace database integrity.

## Indexing

Do not add indexes by superstition.

Each non-obvious index should correspond to an actual query/access pattern,
uniqueness rule, ordering requirement, or measured performance need.

## Transactions

Application use cases own transaction boundaries.

Do not keep external network calls inside database transactions unless there is a
specific verified reason.

## Concurrency

Use optimistic locking for mutable resources where concurrent edits may lose
updates.

Persistence version and REST ETag behavior must remain consistent.

## Redis

Current justified Redis use cases include:

- access-token jti revocation/blacklist
- authentication/session acceleration where needed
- login rate limiting

Do not add read-through/write-through caching to arbitrary business data without
a concrete consistency and workload requirement.

## Future Neo4j

Neo4j is deferred.

If recommendation later requires Neo4j, prefer it as a projection derived from
authoritative business state rather than making a critical PostgreSQL
transaction depend synchronously on Neo4j.
