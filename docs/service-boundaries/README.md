# docs/service-boundaries/

Bounded context maps and service responsibility definitions for TutorNET.

## Purpose

This directory defines:
- Which service is authoritative for each domain concept
- What data each service owns exclusively
- Cross-service dependency graph
- Integration event flow between services

## Ownership Rules

Each piece of data has exactly **one authoritative service**.

No service directly reads another service's database.
Cross-service interaction uses:
- Synchronous REST calls (for query-time needs)
- Integration events (for eventual-consistency reactions)

## Current State

Service boundary documentation will be added as services are designed and instantiated.
Start with a data ownership matrix when the first two services need to interact.
