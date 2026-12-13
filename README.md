# TutorNET

![TutorNET architecture banner](docs/assets/tutornet-banner.svg)

TutorNET is a web platform for tutors and learners. The repository contains a React web client, a purpose-built API Gateway, and independently owned Spring services for identity, profiles, skills, social interaction, tutoring opportunities, scheduling, messaging, reviews, notifications, subscriptions, search, feed, and matching.

This status describes source at `dev` commit [`0709256`](https://github.com/FinalPBL/tutor-net/commit/070925693cef24260ce83a2bccd5c8f8a8325ee4). A source merge is not evidence that an image was built, published, deployed, or accepted in a live journey.

## Delivery status

| State | Evidence and limit |
|---|---|
| **Merged source** | Current `dev` includes the reviewed service and web changes. PR #194 and PR #227 are ancestors of this commit; the direct-Firestore Messaging PR #209 is merged at this commit. |
| **Local verification** | Exact-candidate receipts include Social Graph unit tests (9/9), Messaging (169 unit + 12 integration tests), a Web selector (17/17), and the Messaging Firebase selector (17 passed, 1 skipped). These are targeted receipts on their recorded candidates, not a full-repository run on every current-dev component. The skipped Messaging upstream flow was not accepted as live verification. |
| **Runtime image for this source** | No exact-source local image build is evidenced. The runtime-image build attempt was blocked before launch by Windows `CreateProcess` Error 5. |
| **ECR publication** | No current-dev image digest is verified as published with source provenance. Earlier ECR digests are historical and not established as builds of this commit. |
| **Staging deployment** | The latest recorded read-only snapshot predates this source baseline: Gateway, Web, Notification, Profile, and Social Content had one ready replica; Search, Messaging, and Subscription had zero replicas. Social Content was behind the then-latest ECR digest. This is not a deployment claim for `0709256`. |
| **Live acceptance** | AWS user-journey acceptance, Firebase live messaging/push, and AI-backed matching acceptance are **NOT_RUN**. No D0–D9 completion is claimed. |

Hosted CI records with no executed steps and log-retrieval errors are not represented as passing checks. They are not used here as local verification evidence.

## Architecture

The diagram shows repository responsibilities and intended integration boundaries. It does not describe active Gateway routes or a live deployment. The Gateway starts with no application routes and denies application traffic until reviewed configuration is supplied; see [ADR 0002](docs/adr/0002-spring-cloud-api-gateway.md) and the [Gateway README](gateway/api-gateway/README.md).

```mermaid
flowchart LR
  learner[ Learner ] --> web[React web client]
  tutor[ Tutor ] --> web
  web -. "API calls; route activation not implied" .-> edge[API Gateway<br/>default: no app routes]

  subgraph services["Independent service boundaries"]
    identity[Identity<br/>auth and accounts]
    profile[Profile<br/>tutor and learner profiles]
    skill[Skill<br/>skills, subjects, grades]
    graph[Social Graph<br/>follows and connections]
    content[Social Content<br/>posts and engagement]
    market[Marketplace<br/>opportunities and offers]
    schedule[Scheduling<br/>sessions and availability API]
    message[Messaging<br/>conversation authorization]
    review[Review]
    notify[Notification<br/>inbox and device APIs]
    subscription[Subscription]
    search[Search]
    feed[Feed]
    matching[AI Matching<br/>source present; AI acceptance NOT_RUN]
  end

  edge -. "only explicitly configured routes" .-> services
  message -. "requests chat eligibility" .-> market
  message -. "Admin SDK room, message, and dispatch writes" .-> firestore[(Firebase Firestore)]
  web -. "Firebase SDK member message writes, message/read listeners, own read-marker writes" .-> firestore
  services -. "published REST and event contracts" .-> contracts[contracts/openapi and events]
  services -. "service-owned data; technology varies" .-> stores[(Service-owned data stores)]

  classDef user fill:#eff6ff,stroke:#3568a8,color:#14243a;
  classDef edge fill:#fff4df,stroke:#ad7425,color:#38270c;
  classDef service fill:#edf7f1,stroke:#43805c,color:#173624;
  classDef external fill:#f3efff,stroke:#7258a6,color:#2a1d48;
  class learner,tutor user;
  class edge edge;
  class identity,profile,skill,graph,content,market,schedule,message,review,notify,subscription,search,feed,matching service;
  class firestore,contracts,stores external;
```

On canonical `dev`, authenticated conversation members write messages and advance the room sequence in one Firebase SDK transaction under restrictive Firestore Rules; the Web client also listens for messages/read state and writes its own read marker. Messaging uses the Admin SDK for room/message/dispatch operations and retains a server-authoritative compatibility endpoint. Messaging uses PostgreSQL for conversation authorization/outbox work, as described in [ADR 0002: Messaging and Firestore](docs/adr/0002-messaging-firestore.md). Service APIs and event schemas are documented under [`contracts/`](contracts/README.md).

## Product areas in source

These are code areas present on `dev`; listing them does not imply production availability or end-to-end acceptance.

| Area | Source responsibility |
|---|---|
| Identity | Authentication, accounts, and identity lifecycle |
| Profile | Tutor/learner profiles, details, locations, certificates, and avatars |
| Skill | Skills, subjects, grades, and tutor capabilities |
| Social Graph | Follows and derived connections |
| Social Content | Posts and post interactions |
| Marketplace | Tutoring opportunities, offers, and learning relationships |
| Scheduling | Scheduling API for availability and sessions |
| Messaging | Conversation authorization and Firebase-backed client messaging |
| Review | Reviews |
| Notification | Notifications, push-device registration, and device presence APIs |
| Subscription | Subscription API |
| Search | Search API and read-model maintenance |
| Feed | Paginated social and opportunity feed |
| AI Matching | Matching API source; model-backed behavior is not live-accepted |

Published API documents live in [`contracts/openapi/`](contracts/openapi/). System decisions are in [`docs/adr/`](docs/adr/), and the Gateway's default-deny and activation requirements are documented in its [component guide](gateway/api-gateway/README.md).

## Run the web client

The web app uses Node.js and npm. From the repository root:

```powershell
Set-Location frontend/web
npm ci
Copy-Item .env.example .env.development.local
npm run dev
```

Edit the ignored `.env.development.local` for the local API target; `.env.example` documents `VITE_API_URL`. The app's Firebase messaging code also reads public `VITE_FIREBASE_API_KEY`, `VITE_FIREBASE_AUTH_DOMAIN`, `VITE_FIREBASE_PROJECT_ID`, and `VITE_FIREBASE_APP_ID` values. Use an owner-approved project configuration; this README contains no project credentials or values. A successful local startup does not establish Firebase or backend connectivity.

Available web scripts are `npm run dev`, `npm run build`, `npm run lint`, `npm test`, and `npm run test:e2e`; see [`package.json`](frontend/web/package.json). Tests and builds have not been run as part of this documentation update.

## Repository map

- [`frontend/web/`](frontend/web/) — React and Vite client.
- [`gateway/api-gateway/`](gateway/api-gateway/) — stateless Spring Cloud Gateway; application routes are disabled by default.
- [`services/`](services/) — independently owned Spring service source.
- [`contracts/`](contracts/) — OpenAPI and event contract documents, not executable code.
- [`infrastructure/`](infrastructure/) — deployment and local infrastructure definitions; files here are not proof of an active environment.
- [`docs/adr/`](docs/adr/) — system architecture decisions.

For service-specific configuration, use the target service's `.env.example` and README, checking that its instructions match the current source before relying on historical run steps.
