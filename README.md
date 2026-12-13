# TutorNET

![TutorNET — a platform for tutors and learners](docs/assets/tutornet-banner.svg)

**A tutoring platform for learners and tutors.** TutorNET brings profiles, learning opportunities, scheduling, messaging, community features, and notifications together across a React web client and independently owned service modules.

> **Source snapshot:** `dev` at [`9816c530`](https://github.com/FinalPBL/tutor-net/commit/9816c5302766b9db4e3f8a361da375c516b77ce4). Merged source does not by itself establish a built image, deployment, or live acceptance. See the [current release status and blocker register](docs/release/STATUS.md).

## What you can do

| Journey | Capabilities in source |
|---|---|
| Discover and connect | Tutor and learner profiles, skill and grade catalogs, search, follows, social posts, and a paginated feed. |
| Arrange learning | Learners publish opportunities, tutors submit offers, accepted offers form learning relationships, and Scheduling manages availability and sessions. Reviews record post-session feedback. |
| Message directly | Eligible users obtain a Firebase custom token and use the Firestore SDK for member-authorized message transactions and listeners. Messaging also owns server-side authorization and dispatch recovery. |
| Stay informed | The Notification service owns the inbox and device APIs. Optional Web Push refreshes the inbox; a push payload is not the inbox record. |
| Match thoughtfully | AI Matching source provides a deterministic eligibility and recommendation baseline. Model-backed inference and a live authenticated journey are not accepted as verified. |

These are source capabilities, not a claim that every service or route is currently deployed or reachable.

## Architecture at a glance

```mermaid
flowchart TD
  classDef actor fill:#374151,stroke:#d1d5db,stroke-width:2px,color:#fff
  classDef client fill:#1e40af,stroke:#bfdbfe,stroke-width:2px,color:#fff
  classDef edge fill:#5b21b6,stroke:#ddd6fe,stroke-width:2px,color:#fff
  classDef service fill:#0f766e,stroke:#99f6e4,stroke-width:2px,color:#fff
  classDef contract fill:#c2410c,stroke:#fed7aa,stroke-width:2px,color:#fff
  classDef data fill:#047857,stroke:#a7f3d0,stroke-width:2px,color:#fff

  person((Learner or tutor)):::actor
  web([React and Vite web client]):::client
  gateway([Spring Cloud API Gateway<br/>default: no application routes]):::edge
  services([14 service modules<br/>independent service boundaries]):::service
  contracts([OpenAPI and event contracts]):::contract
  stores[(Service-owned data)]:::data

  person --> web
  web -.->|environment-configured API origin| gateway
  gateway -.->|reviewed routes only; default is none| services
  services -.-> contracts
  services --> stores
```

This is repository topology, not live route exposure. The Gateway starts with no application routes and denies application traffic until reviewed configuration is supplied; see the [Gateway ADR](docs/adr/0002-spring-cloud-api-gateway.md) and [Gateway guide](gateway/api-gateway/README.md). Published API and event schemas live under `contracts/`; services retain their own domain code and data ownership.

## Direct Firestore Messaging

### Browser chat path

```mermaid
flowchart LR
  classDef client fill:#1e40af,stroke:#bfdbfe,stroke-width:2px,color:#fff
  classDef external fill:#047857,stroke:#a7f3d0,stroke-width:2px,color:#fff

  web([Web client]):::client
  firestore[(Firestore)]:::external

  web -->|member message plus room sequence transaction| firestore
  web -.->|read/listen to messages and read state; write own read marker| firestore
```

Firestore Rules allow members to create a message while advancing the room sequence atomically; they deny client dispatch writes. The Web client listens to messages and read state and may write its own read marker.

### Server eligibility and recovery path

```mermaid
flowchart LR
  classDef client fill:#1e40af,stroke:#bfdbfe,stroke-width:2px,color:#fff
  classDef service fill:#5b21b6,stroke:#ddd6fe,stroke-width:2px,color:#fff
  classDef external fill:#047857,stroke:#a7f3d0,stroke-width:2px,color:#fff
  classDef data fill:#c2410c,stroke:#fed7aa,stroke-width:2px,color:#fff

  web([Web client]):::client
  messaging([Messaging service]):::service
  marketplace([Marketplace]):::service
  firestore[(Firestore)]:::external
  postgres[(PostgreSQL outbox)]:::data

  web -->|create conversation and request chat token| messaging
  messaging -->|verify matched users| marketplace
  messaging -->|Admin SDK room and compatibility writes; scan dispatches| firestore
  messaging -->|enqueue deterministic outbox event| postgres
```

The server uses the Admin SDK for room and compatibility operations; recovery scans dispatches and enqueues deterministic events in PostgreSQL. Firestore and PostgreSQL do not share a transaction. See [Messaging](services/messaging-service/README.md) and [ADR 0002 — Messaging and Firestore](docs/adr/0002-messaging-firestore.md).

## Service catalog

The repository currently contains these 14 service modules. The table describes their source responsibilities; it does not assert runtime availability.

| Service | Responsibility |
|---|---|
| [AI Matching](docs/architecture/ai-matching-v1.md) | Deterministic eligibility and recommendation baseline; model-backed acceptance is pending. |
| [Feed](services/feed-service/src/main/) | Paginated feed of social posts and tutoring opportunities. |
| [Identity](services/identity-service/src/main/) | Accounts, authentication, sessions, and roles. |
| [Marketplace](services/marketplace-service/src/main/) | Learner opportunities, tutor offers, and accepted learning relationships. |
| [Messaging](services/messaging-service/) | Conversation eligibility, Firebase chat tokens, Firestore coordination, and dispatch recovery. |
| [Notification](services/notification-service/src/main/) | Durable inbox, device registration, push delivery, and optional device presence. |
| [Profile](services/profile-service/src/main/) | Tutor and learner profiles and profile media. |
| [Review](services/review-service/src/main/) | Reviews and reputation. |
| [Scheduling](services/scheduling-service/src/main/) | Availability and session workflows. |
| [Search](services/search-service/src/main/) | Search APIs and service-owned projections. |
| [Skill](services/skill-service/src/main/) | Skills, subjects, grades, and tutor capabilities. |
| [Social Content](services/social-content-service/src/main/) | Social posts and post interactions. |
| [Social Graph](services/social-graph-service/src/main/) | Follows and connection state. |
| [Subscription](services/subscription-service/src/main/) | Subscription and entitlement workflows. |

## Smart Notifications and reliability

- Push is opt-in in the Web client. Foreground and service-worker messages refresh the authenticated Notification inbox; the inbox API remains authoritative.
- Device presence is scoped to a device and session while a signed-in user views a conversation. Presence and push delivery depend on service configuration; live delivery is not verified.
- Selected service flows use PostgreSQL outbox or inbox patterns with retry and deduplication. Kafka delivery is at least once where documented; TutorNET does not claim system-wide exactly-once processing or high availability.

## AI and machine learning

The AI Matching service documents a deterministic baseline: apply hard eligibility checks first, then return stable, explainable ordering from available owner data. It does not establish a live E5 embedding, Qwen inference, LangGraph workflow, or model-backed Web/Gateway journey. See the [AI Matching architecture](docs/architecture/ai-matching-v1.md) and the current [release status](docs/release/STATUS.md).

## Run the Web client

Prerequisites: Node.js and npm. From the repository root in PowerShell:

```powershell
Set-Location frontend/web
npm ci
Copy-Item .env.example .env.development.local
npm run dev
```

This starts the Web development server only. [`frontend/web/.env.example`](frontend/web/.env.example) documents `VITE_API_URL`; the development server proxies `/api` to that configured backend. API-dependent journeys require the corresponding local service or edge to be running. The app has no mock login or demo account. Firebase Web app values and the public VAPID key must come from the owner-approved project; never place Admin credentials in the Web bundle. See [Web setup](docs/frontend/README.md), [Web scripts](frontend/web/package.json), [Web push integration](frontend/web/docs/integration/notification-service.md), and [Messaging Firebase setup](services/messaging-service/firebase/README.md).

## Contracts, operations, and contribution

| Need | Guide |
|---|---|
| OpenAPI and event schemas | [`contracts/`](contracts/README.md) |
| System decisions | [`docs/adr/`](docs/adr/README.md) |
| Frontend architecture and conventions | [`docs/frontend/`](docs/frontend/README.md) |
| Local and service operations | [`docs/operations/`](docs/operations/README.md) |
| AWSR design and current deployment gates | [AWSR source guide](infrastructure/terraform/awsr-demo/README.md) and [release status](docs/release/STATUS.md) |
| Service ownership and implementation rules | [`AGENTS.md`](AGENTS.md) and the target service's README |
