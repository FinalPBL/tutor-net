# scripts/

Workspace-level automation scripts for TutorNET.

---

## Available Scripts

| Script | Purpose |
|---|---|
| [`create-service.ps1`](create-service.ps1) | Instantiate a new business microservice from the golden template |
| [`create-service.sh`](create-service.sh) | Same, for macOS/Linux without PowerShell (see below) |

---

## create-service.ps1

Instantiates a new TutorNET business service from `spring-backend-microservice-template/`.

### Usage

```powershell
.\scripts\create-service.ps1 `
    -Name profile-service `
    -Package com.tutornet.profile
```

On macOS/Linux, `create-service.sh` performs the same steps without PowerShell
(needs bash, perl and a JDK). It reads the generated `AGENTS.md` text from
`create-service.ps1`, so change that text in the `.ps1` only.

```bash
./scripts/create-service.sh profile-service com.tutornet.profile [--dry-run]
```

### Parameters

| Parameter | Required | Description |
|---|---|---|
| `-Name` | ✅ | Service directory name and Maven artifactId. Lowercase, alphanumeric + hyphens. |
| `-Package` | ✅ | Java base package (e.g. `com.tutornet.profile`). |
| `-DryRun` | ❌ | Prints what would be done without creating any files. |

### What the Script Does

1. Validates service name (lowercase, hyphenated, no trailing hyphen)
2. Validates Java package (valid dot-separated identifier)
3. Verifies the golden template exists
4. Ensures the target directory does not already exist
5. Copies the template into `services/<name>/` — **excluding** `target/`, `logs/`, `*.log`, `*.log.gz`, `.git/`, and the nested template artifact
6. Relocates Java source tree from `com/company/microservice` to your package
7. Renames the main application class Java file
8. Applies text replacements: artifactId, application name, class names, package declarations
9. Replaces template-only governance with a service-appropriate `AGENTS.md`
10. Normalizes Java formatting after package renaming with the bundled Maven wrapper, then removes the generated `target/`
11. Verifies minimum viable structure
12. Reports next steps

### What the Script Does NOT Do

- Does **not** create business database schema
- Does **not** enable Outbox, Inbox, or Idempotency
- Does **not** create Kafka consumers or producers
- Does **not** add business domain code
- Does **not** run the complete `clean verify` build; run it after instantiation
- Does **not** commit to Git (developer reviews and commits manually)

### Dry Run

Always available for preview:

```powershell
.\scripts\create-service.ps1 -Name profile-service -Package com.tutornet.profile -DryRun
```

---

## Golden Template Location

The golden template is located at:

    D:\tutor-net\spring-backend-microservice-template\

Logical role: `templates/spring-backend-microservice-template` (physical move deferred).

## Service Output Location

Instantiated services are created at:

    D:\tutor-net\services\<service-name>\
