# TutorNET Mobile (Android)

Native Android client for TutorNET, implemented in **Kotlin + Jetpack Compose**. UI is developed against the [PBL6 TutorNET Figma file](https://www.figma.com/design/1CAT8HGWvQx5GEVWmoiNtv/PBL6--Tutornet) and starts with deterministic fake repositories while backend APIs are under development.

**Status:** Android Studio project scaffold created; no screen or API integration should be considered implemented until code and tests prove it.

## 1. Project location

```text
tutor-net/
└── frontend/
    └── app/                   # Android Studio project ROOT
        ├── AGENTS.md          # AI agent rules
        ├── README.md          # This guide
        ├── settings.gradle.kts
        ├── build.gradle.kts
        ├── gradle/
        ├── gradlew / gradlew.bat
        └── app/               # Gradle Android APPLICATION MODULE
            ├── build.gradle.kts
            └── src/main/
                ├── AndroidManifest.xml
                ├── java/com/tutornet/app/
                └── res/
```

Keep the package name `com.tutornet.app` if this was chosen in Android Studio. Do not nest a new Android project one more level below `frontend/app/`.

## 2. Prerequisites & local run

- Android Studio with Android SDK compatible with the generated Gradle/AGP configuration.
- JDK configured by Android Studio/Gradle; **use actual versions from the Gradle files**, do not assume versions from this README.
- Android emulator or connected Android device.

Open **`frontend/app/`** as an Android Studio project. Gradle Sync, select the `app` run configuration, and run on an emulator.

From `frontend/app/`:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

On Windows PowerShell/CMD replace `./gradlew` with `./gradlew.bat` or `gradlew.bat`. UI/instrumented tests will be added once the Compose test framework is configured; do not infer success from the existence of scripts.

## 3. Architecture

The authoritative documents are:

- `frontend/app/AGENTS.md` — rules for AI coding agents.
- `docs/frontend/app-architecture.md` — feature-first, MVVM, Repository, domain/use-case boundaries.
- `docs/frontend/coding-conventions.md` — naming, state, files, dependencies and code quality.
- `docs/frontend/frontend-testing.md` — test strategy.
- `docs/frontend/frontend-backend-boundary.md` — API ownership and mock behavior.

Expected implementation direction (create folders **only when needed**):

```text
app/src/main/java/com/tutornet/app/
├── MainActivity.kt
├── navigation/                  # App navigation graph and destinations
├── core/
│   ├── design/                  # theme, typography, design tokens, reusable UI
│   ├── network/                 # only when real transport is needed
│   ├── security/                # authenticated session storage later
│   └── error/                   # common error mapping, only when needed
└── feature/
    ├── auth/
    │   ├── presentation/       # LoginScreen, LoginViewModel, UI state
    │   ├── domain/             # AuthRepository, relevant models/use cases
    │   └── data/
    │       └── fake/           # FakeAuthRepository, AuthFixtures
    ├── feed/
    │   ├── presentation/
    │   ├── domain/
    │   └── data/fake/
    └── socialcontent/
        ├── presentation/
        ├── domain/
        └── data/fake/
```

Use **one Android application module initially**, organize Kotlin packages by feature. Do not create a Gradle module for every Figma frame. Shared UI components go into `core/design` only when genuinely reusable.

## 4. Mock-first development

A `Screen`/`ViewModel` talks to a repository **interface**, not a fake class, Retrofit API or database. The fake implementation belongs in the feature's `data/fake/` directory and is bound by dependency injection at app startup. The later real API adapter implements the same repository contract.

- Sample content and stable mock IDs belong to fixture files, not Compose source.
- Fake interactions must change state consistently across screens.
- Support deterministic loading/error/empty cases for tests.
- Never invent production API endpoints or DTO fields to justify mock data.
- Record any missing backend capability as `BACKEND_CONTRACT_GAP`.

Production auth, token storage, offline sync and push notifications require their own explicit security and lifecycle design; fake login must not claim to provide real authentication.

## 5. Figma screen tracking

| Screen | Figma node | Feature | Current state |
|---|---|---|---|
| Đăng nhập | `475:31` | auth | Planned |
| Trang chủ / Feed | `475:32` | feed | Planned |
| Bài viết & bình luận | `475:33` | socialcontent | Planned |
| Tạo bài viết | `475:34` | socialcontent | Planned |
| Notifications (selected frame) | `506:1237` | notification | Needs verification |

**Important:** this is only the set of nodes confirmed so far, NOT the complete Figma frame inventory. Do not invent unverified Figma node IDs, design measurements or acceptance status.

Each screen must have a specification containing exact Figma link/node, screenshot, measurements, design tokens, assets, navigation, interactions, states, mock contract and screenshot-verification notes. Use `03_FIGMA_FRAME_SPEC_TEMPLATE.md` to create it.

## 6. Phase plan

| Phase | Scope | Completion evidence |
|---|---|---|
| 00 | Figma frame audit and mapping | Frame index and screen specs |
| 01 | Android foundation | Gradle sync, debug build and launch |
| 02 | Design system | Reusable Compose components and previews aligned to Figma |
| 03 | Authentication UI | Login screen, fake session and navigation working |
| 04 | Feed and Social Content | Feed/post/comment flows use stateful fake repositories |
| 05 | Other verified mobile screens | Each screen implemented from its own Figma evidence |
| 06 | Visual & functional QA | Emulator screenshots, diff checks and UI tests |
| 07 | Real API integration | Contracts verified and fake bindings replaced as needed |

Work in small vertical increments. For each screen: **read Figma -> write spec -> code Compose -> render screenshot -> compare -> fix -> test -> document**.

## 7. AI coding prompts

The mobile work kit is stored in the Android project root:

- `00_MOBILE_PHASE_PLAN.md`
- `01_MASTER_AI_FIGMA_TO_COMPOSE_PROMPT.md`
- `02_LOGIN_475-31_AI_PROMPT.md`
- `03_FIGMA_FRAME_SPEC_TEMPLATE.md`

Use `01_MASTER_AI_FIGMA_TO_COMPOSE_PROMPT.md` as the base prompt for every verified frame; start with `02_LOGIN_475-31_AI_PROMPT.md`. Always provide AI with the actual Figma screenshot and design-context properties when available: an XML/node tree alone does not guarantee exact visual fidelity.

## 8. Acceptance criteria per screen

1. Corresponding exact Figma node and screenshot were identified.
2. Debug app builds and renders on emulator at the reference viewport.
3. Layout, typography, colors, spacing, assets and system-bar insets are compared against Figma, with any deviations recorded.
4. All visible controls have meaningful behavior through state/callbacks.
5. State survives appropriate recomposition/configuration transitions; loading, errors, empty and retry are handled.
6. Mock data is injected via repository boundaries, not embedded in Compose.
7. Accessibility labels, minimum touch targets, keyboard handling and scalable text are checked.
8. Relevant tests pass and the actual executed commands/results are reported.

## 9. Contribution rules

Only modify `frontend/app/**` (and explicitly requested `docs/frontend/**`) for mobile work. Read `AGENTS.md` and project governance before changes. Follow **reuse before create**. Do not modify backend implementation from a mobile task. Never commit `.gradle/`, `.idea/` machine-specific state, `local.properties`, signing keys or secrets; review `.gitignore` before staging files.
