<#
.SYNOPSIS
    Instantiates a new TutorNET business microservice from the golden backend template.

.DESCRIPTION
    Copies the spring-backend-microservice-template into services/<Name> and performs
    the minimum safe renaming:
      - Maven artifactId and name
      - spring.application.name default value in application.yml
      - Java base package (com.company.microservice -> <Package>)
      - Main application class name

    All optional capabilities are left DISABLED.
    No business schema is created.
    No Outbox/Inbox/Idempotency is enabled.

.PARAMETER Name
    The service directory name and Maven artifactId (e.g. profile-service).
    Must be lowercase, alphanumeric and hyphen only.

.PARAMETER Package
    The Java base package for this service (e.g. com.tutornet.profile).
    Must be a valid dot-separated Java package identifier.

.PARAMETER DryRun
    When present, prints what would be done without creating any files.

.EXAMPLE
    .\scripts\create-service.ps1 -Name profile-service -Package com.tutornet.profile

.EXAMPLE
    .\scripts\create-service.ps1 -Name profile-service -Package com.tutornet.profile -DryRun
#>

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$Name,

    [Parameter(Mandatory = $true)]
    [string]$Package,

    [switch]$DryRun
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------

$RepoRoot       = Split-Path -Parent $PSScriptRoot
$TemplateDir    = Join-Path $RepoRoot 'spring-backend-microservice-template'
$ServicesDir    = Join-Path $RepoRoot 'services'
$TargetDir      = Join-Path $ServicesDir $Name

$TemplatePackage       = 'com.company.microservice'
$TemplatePackagePath   = 'com/company/microservice'
$TemplateArtifactId    = 'spring-backend-microservice-template'
$TemplateAppName       = 'microservice-template'
$TemplateClassName     = 'MicroserviceTemplateApplication'

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

function Write-Step([string]$Message) {
    Write-Host "  --> $Message" -ForegroundColor Cyan
}

function Write-DryRun([string]$Message) {
    Write-Host "  [DRY-RUN] $Message" -ForegroundColor Yellow
}

function Write-Success([string]$Message) {
    Write-Host "  OK  $Message" -ForegroundColor Green
}

function Write-Fail([string]$Message) {
    Write-Host "  FAIL $Message" -ForegroundColor Red
    exit 1
}

# ---------------------------------------------------------------------------
# Step 1: Validate service name
# ---------------------------------------------------------------------------

Write-Host ""
Write-Host "=== TutorNET Service Instantiation ===" -ForegroundColor White
Write-Host ""

Write-Step "Validating service name: '$Name'"

if ($Name -notmatch '^[a-z][a-z0-9\-]+[a-z0-9]$') {
    Write-Fail "Service name '$Name' is invalid. Use lowercase alphanumeric characters and hyphens (e.g. profile-service)."
}

Write-Success "Service name '$Name' is valid."

# ---------------------------------------------------------------------------
# Step 2: Validate package
# ---------------------------------------------------------------------------

Write-Step "Validating Java package: '$Package'"

if ($Package -notmatch '^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$') {
    Write-Fail "Package '$Package' is invalid. Use dot-separated lowercase Java package identifiers (e.g. com.tutornet.profile)."
}

Write-Success "Package '$Package' is valid."

# ---------------------------------------------------------------------------
# Step 3: Verify golden template exists
# ---------------------------------------------------------------------------

Write-Step "Checking golden template at: $TemplateDir"

if (-not (Test-Path $TemplateDir)) {
    Write-Fail "Golden template not found at '$TemplateDir'. Ensure spring-backend-microservice-template exists at the repository root."
}

if (-not (Test-Path (Join-Path $TemplateDir 'pom.xml'))) {
    Write-Fail "Template directory exists but pom.xml is missing. Template may be corrupt."
}

Write-Success "Golden template found."

# ---------------------------------------------------------------------------
# Step 4: Ensure target does not exist
# ---------------------------------------------------------------------------

Write-Step "Checking target does not already exist: $TargetDir"

if (Test-Path $TargetDir) {
    Write-Fail "Target directory '$TargetDir' already exists. Remove it first or choose a different name."
}

Write-Success "Target directory does not exist."

# ---------------------------------------------------------------------------
# Step 5: Derive class name from package
# ---------------------------------------------------------------------------

# e.g. com.tutornet.profile -> Profile
$PackageParts   = $Package -split '\.'
$LastPart       = $PackageParts[-1]
$ServiceClassName = ($LastPart.Substring(0,1).ToUpper() + $LastPart.Substring(1)) + 'Application'
$PackagePath    = $Package -replace '\.', '/'

Write-Step "Derived main class name: $ServiceClassName"
Write-Step "Derived package path:    $PackagePath"

# ---------------------------------------------------------------------------
# Summary before proceeding
# ---------------------------------------------------------------------------

Write-Host ""
Write-Host "--- Instantiation Plan ---" -ForegroundColor White
Write-Host "  Source template : $TemplateDir"
Write-Host "  Target service  : $TargetDir"
Write-Host "  Maven artifactId: $Name"
Write-Host "  Java package    : $Package  (was: $TemplatePackage)"
Write-Host "  Main class      : $ServiceClassName  (was: $TemplateClassName)"
Write-Host "  Optional caps   : ALL DISABLED (enable explicitly after instantiation)"
Write-Host ""

if ($DryRun) {
    Write-DryRun "DRY RUN mode — no files will be created."
    Write-DryRun "Re-run without -DryRun to execute."
    Write-Host ""
    exit 0
}

# ---------------------------------------------------------------------------
# Step 6: Copy template
# ---------------------------------------------------------------------------

Write-Step "Copying template to $TargetDir ..."

# Exclude build output, runtime log directories, and nested template artifacts.
# Also excludes individual *.log and *.log.gz runtime files (defensive depth).
$ExcludeItems = @('target', '.git', 'logs', 'spring-backend-microservice-template')

function Copy-TemplateDir {
    param([string]$Source, [string]$Destination)

    New-Item -ItemType Directory -Force -Path $Destination | Out-Null

    Get-ChildItem -LiteralPath $Source -Force | ForEach-Object {
        $ItemName = $_.Name

        # Skip build output, runtime log artifacts, and nested template artifacts
        $IsRuntimeLog = (-not $_.PSIsContainer) -and
            ($ItemName -like '*.log' -or $ItemName -like '*.log.gz')

        if ($ItemName -in $ExcludeItems -or $IsRuntimeLog) {
            return
        }

        $SourcePath = $_.FullName
        $DestPath   = Join-Path $Destination $ItemName

        if ($_.PSIsContainer) {
            Copy-TemplateDir -Source $SourcePath -Destination $DestPath
        } else {
            Copy-Item -LiteralPath $SourcePath -Destination $DestPath -Force
        }
    }
}

Copy-TemplateDir -Source $TemplateDir -Destination $TargetDir

Write-Success "Template files copied."

# ---------------------------------------------------------------------------
# Step 7: Rename Java source package directory tree
# ---------------------------------------------------------------------------

Write-Step "Relocating Java sources from '$TemplatePackagePath' to '$PackagePath' ..."

function Join-PathSegments {
    param(
        [Parameter(Mandatory = $true)]
        [string]$BasePath,

        [Parameter(Mandatory = $true)]
        [string[]]$Segments
    )

    $Result = $BasePath

    foreach ($Segment in $Segments) {
        $Result = Join-Path -Path $Result -ChildPath $Segment
    }

    return $Result
}

$SrcMainJava = Join-PathSegments `
    -BasePath $TargetDir `
    -Segments @('src', 'main', 'java')

$SrcTestJava = Join-PathSegments `
    -BasePath $TargetDir `
    -Segments @('src', 'test', 'java')

function Relocate-JavaPackage {
    param([string]$Root)

    if (-not (Test-Path $Root)) { return }

    $OldPkgDir = Join-PathSegments `
    -BasePath $Root `
    -Segments ($TemplatePackagePath -split '/')

    $NewPkgDir = Join-PathSegments `
    -BasePath $Root `
    -Segments ($PackagePath -split '/')

    if (Test-Path $OldPkgDir) {
        # Create parent of new package path
        $NewPkgParent = Split-Path $NewPkgDir -Parent
        New-Item -ItemType Directory -Force -Path $NewPkgParent | Out-Null

        # Move entire tree
        Move-Item -LiteralPath $OldPkgDir -Destination $NewPkgDir -Force

        # Clean up empty parent directories (com/company etc.)
        $CleanDir = Split-Path $OldPkgDir -Parent
        while ($CleanDir -ne $Root) {
            if (@(Get-ChildItem -LiteralPath $CleanDir -Force).Count -eq 0) {
                Remove-Item -LiteralPath $CleanDir -Force
            }
            $CleanDir = Split-Path $CleanDir -Parent
        }
    }
}

Relocate-JavaPackage -Root $SrcMainJava
Relocate-JavaPackage -Root $SrcTestJava

Write-Success "Java source directories relocated."

# ---------------------------------------------------------------------------
# Step 7b: Rename the main application class Java file
# ---------------------------------------------------------------------------

Write-Step "Renaming main application class file: $TemplateClassName.java -> $ServiceClassName.java ..."

$MainClassPackageDir = Join-PathSegments `
    -BasePath $SrcMainJava `
    -Segments ($PackagePath -split '/')

$MainClassOldPath = Join-Path `
    $MainClassPackageDir `
    "$TemplateClassName.java"

$MainClassNewPath = Join-Path `
    $MainClassPackageDir `
    "$ServiceClassName.java"

if (Test-Path $MainClassOldPath) {
    Rename-Item -LiteralPath $MainClassOldPath -NewName "$ServiceClassName.java"
    Write-Success "Main class file renamed to $ServiceClassName.java"
} elseif (Test-Path $MainClassNewPath) {
    Write-Success "Main class file already named $ServiceClassName.java (no rename needed)"
} else {
    Write-Host "  WARNING: Could not locate main class file at expected path: $MainClassOldPath" -ForegroundColor Yellow
    Write-Host "  Review the service main class filename manually." -ForegroundColor Yellow
}

# ---------------------------------------------------------------------------
# Step 8: Text replacements across all files
# ---------------------------------------------------------------------------

Write-Step "Applying text replacements across service files ..."

$FilesToProcess = Get-ChildItem -LiteralPath $TargetDir -Recurse -File |
    Where-Object {
        $_.Extension -in @('.java', '.xml', '.yml', '.yaml', '.properties',
                           '.md', '.txt', '.gitignore', '.dockerignore',
                           '.editorconfig', '.env.example')
    }

$ReplacementCount = 0

foreach ($File in $FilesToProcess) {
    $Content     = Get-Content -LiteralPath $File.FullName -Raw -Encoding UTF8
    $NewContent  = $Content

    # 1. Java package declaration: package com.company.microservice -> package <package>
    $NewContent  = $NewContent -replace [regex]::Escape($TemplatePackage), $Package

    # 2. Maven artifactId
    $NewContent  = $NewContent -replace [regex]::Escape($TemplateArtifactId), $Name

    # 3. spring.application.name default value
    $NewContent  = $NewContent -replace [regex]::Escape($TemplateAppName), $Name

    # 4. Main application class name
    $NewContent  = $NewContent -replace [regex]::Escape($TemplateClassName), $ServiceClassName

    # 5. Maven <name> element in pom.xml: derive a human-readable name
    $HumanName   = (Get-Culture).TextInfo.ToTitleCase(($Name -replace '-', ' '))
    $NewContent  = $NewContent -replace '<name>Spring Backend Microservice Template</name>',
                               "<name>$HumanName</name>"

    # 6. Maven <description> element
    $NewContent  = $NewContent -replace '<description>Business-free Spring Boot reference template for backend microservices</description>',
                               "<description>TutorNET $HumanName</description>"

    if ($NewContent -ne $Content) {
        # Write without BOM: PowerShell 5 Set-Content -Encoding UTF8 adds BOM which breaks Java compiler.
        # Use .NET API with explicit UTF-8 no-BOM encoding.
        $Utf8NoBom = [System.Text.UTF8Encoding]::new($false)
        [System.IO.File]::WriteAllText($File.FullName, $NewContent, $Utf8NoBom)
        $ReplacementCount++
    }
}

Write-Success "Text replacements applied to $ReplacementCount file(s)."

# ---------------------------------------------------------------------------
# Step 9: Replace template-only metadata with service-appropriate governance
# ---------------------------------------------------------------------------

Write-Step "Writing service-appropriate AGENTS.md ..."

# The nested spring-backend-microservice-template/ artifact directory if accidentally copied
# (should already be excluded by Copy-TemplateDir, but defence-in-depth)
$NestedTemplate = Join-Path $TargetDir 'spring-backend-microservice-template'
if (Test-Path $NestedTemplate) {
    Remove-Item -LiteralPath $NestedTemplate -Recurse -Force
    Write-Host "    Removed: nested spring-backend-microservice-template/ artifact"
}

# Generate a service-appropriate AGENTS.md (engineering governance for humans + AI).
# The template AGENTS.md contains template-maintenance-only sections ("TEMPLATE CONSTRAINT",
# template orientation notes) that must NOT appear in a deployed business service.
# This generated file preserves ALL engineering rules while replacing template meta-text
# with service-specific context.
$ServiceAgentsMdPath = Join-Path $TargetDir 'AGENTS.md'
$HumanNameForAgents  = (Get-Culture).TextInfo.ToTitleCase(($Name -replace '-', ' '))

$ServiceAgentsMdContent = @'
# AGENTS.md — AI Coding Agent Bootstrap Contract

This file is the **AI entry point** for the **__SERVICE_NAME__** business service.
Read this file **completely** before any other action.

---

## MANDATORY READING ORDER

Before writing a single line of code, read these files IN ORDER:

1. **This file** (AGENTS.md)
2. ``docs/00-start-here/README.md`` — orientation and decision ladder
3. ``docs/00-start-here/template-capability-map.md`` — what platform capabilities already exist
4. ``docs/00-start-here/do-not-reimplement.md`` — anti-duplication index
5. ``docs/00-start-here/code-placement-matrix.md`` — where code belongs
6. ``docs/architecture/cqrs.md`` when evaluating command/query separation
7. ``docs/recipes/README.md`` when a matching recipe exists
8. ``docs/ai-development/ai-coding-rules.md`` for AI-assisted changes
9. The specific files involved in the feature you are implementing

---

## HARD RULES (non-negotiable)

### Search Before Create
- **Never claim a capability does not exist** before searching the repository with at least two different search terms.
- **Never create a class, config property, table, or event field** without first checking source, test, and migration files.
- **Never duplicate a technical utility** because a package was missed.

### Architecture Boundaries
- **Never bypass application ports for convenience.** Flow: ``Controller → Use Case (via port) → Adapter → Repository/External``.
- **Never call JpaRepository directly from a REST controller.** Enforced by ArchUnit.
- **Never put Spring/JPA/Kafka/Redis concepts in the domain package.** Domain is pure Java.
- **Never put business logic in controllers.** Controllers are thin adapters.
- **Never call adapter.out code from adapter.in code.** Enforced by ArchUnit.

### Infrastructure Reuse
- **Never create a second ``RequestContext`` / correlation mechanism** — use ``RequestContextHolder``.
- **Never create a second error envelope** — use ``ProblemDetail`` via ``ApiProblemFactory``.
- **Never create a second ID abstraction** — use ``IdGenerator`` / ``RandomUuidGenerator``.
- **Never create a second clock abstraction** — use the ``Clock`` bean from ``TimeConfiguration``.
- **Never publish reliable domain events using ad-hoc DB-then-Kafka** — use the Outbox when at-least-once reliability is required.
- **Never infer CQRS from HTTP verbs or command/query names.** No CQRS runtime/types, read/write stores, or projection pipeline is implemented; follow ``docs/architecture/cqrs.md`` before future service-specific adoption.
- **Never create a second idempotency mechanism** — use ``IdempotencyFilter`` + ``IdempotencyStore`` and opt individual MVC operations in with ``@IdempotentOperation`` only when replay is safe.
- **Never confuse idempotency with optimistic concurrency.** Reuse ``VersionEtag`` for service-owned ETag/If-Match handling.
- **Do not create or use idempotency table, outbox table, or inbox table**, associated Spring beans, or JPA entities unless the service architecture explicitly enables that capability (``platform.idempotency.enabled=true``, ``platform.messaging.outbox.enabled=true``, or ``platform.messaging.inbox.enabled=true``). Core migrations run by default; optional migrations, beans, and JPA entities are loaded only when enabled.

### Service Boundaries
- **Never import another service's JPA entities or persistence internals.** Cross-service interaction uses REST or integration events only.
- **Never share a database with another service.** This service owns its schema exclusively.
- **Never enable optional capabilities by assumption.** Outbox, Inbox, Idempotency, Cache, Kafka are disabled by default; enable explicitly per product requirement.
- **Never place business schema migrations in the golden template.** Migrations belong here in ``src/main/resources/db/migration/``.
- **Never create generic CRUD bases** (``BaseController``, ``BaseService``, ``GenericRepository<T>``).
- **Never create shared business-domain JARs.** Use REST contracts or event schemas.

### Safety
- **Never weaken security** (never change ``DENY_ALL`` mode without explicit product decision).
- **Never weaken tests** (do not delete, disable, or mock away meaningful assertions).
- **Never weaken JaCoCo thresholds** (minimum 60% instruction coverage).
- **Never weaken ArchUnit rules** to make a build pass.
- **Never log secrets**, access tokens, client secrets, or passwords.
- **Never claim exactly-once Kafka delivery** without 2PC or Kafka Transactions configuration.

### Verification
- **Never claim the build passes** without running the Maven Wrapper clean verify command for the current OS.
- **Never commit or push** without explicit authorization.

---

## IMPLEMENTATION WORKFLOW

For every feature request:

``````
1. READ  → docs/00-start-here/ files
2. SEARCH → existing capability (by concept, interface, implementation, config, test)
3. CLASSIFY → REUSE | EXTEND | COMPOSE | REPLACE_WITH_JUSTIFICATION | CREATE
4. PLAN  → identify affected files and layer placement
5. CODE  → minimum justified change
6. TEST  → add/update tests covering new behavior
7. VERIFY → Maven Wrapper -U -B -ntp clean verify (must pass, 0 failures)
``````

CREATE is the last option. REUSE is the first.

---

## CODE PLACEMENT RULE

Ask: **WHAT RESPONSIBILITY DOES THIS CODE HAVE?**

| Responsibility | Package |
|---|---|
| Domain invariant / Entity / Value Object | ``domain`` |
| Use case / application orchestration | ``application.usecase`` |
| Inbound application contract | ``application.port.in`` |
| Outbound dependency contract | ``application.port.out`` |
| REST controller | ``adapter.in.web`` |
| Kafka/event consumer | ``adapter.in.messaging`` |
| JPA persistence adapter | ``adapter.out.persistence`` |
| Outbound REST integration | ``adapter.out.http`` |
| Kafka publisher adapter | ``adapter.out.messaging`` |
| Cross-cutting reusable technical infrastructure | ``platform`` |
| Flyway migration | ``resources/db/migration`` |

If unsure: read ``docs/00-start-here/code-placement-matrix.md``.

---

## DEPENDENCY RULES (enforced by ArchUnit)

``````
domain
  └── NO Spring, NO JPA, NO HTTP, NO Kafka, NO Redis

application
  └── domain + ports only
  └── NO direct JpaRepository
  └── NO direct KafkaTemplate
  └── NO adapter implementations

adapter.in
  └── calls application ports
  └── NO adapter.out dependencies

adapter.out
  └── implements application outbound ports
  └── NO adapter.in dependencies

platform
  └── reusable technical infrastructure only
  └── NO business domain code
``````

---

## FORBIDDEN ABSTRACTIONS

Do not create any of these without at least two concrete justified usages:
- ``BaseController``, ``BaseService``, ``GenericRepository<T>``
- Generic CRUD engine or massive ``BaseEntity``
- Generic Saga engine
- Distributed-lock-by-default
- Retry-everything interceptor
- Cache-everything abstraction

---

## NAVIGATION

| Need | Go to |
|---|---|
| What capabilities exist | ``docs/00-start-here/template-capability-map.md`` |
| Anti-duplication lookup | ``docs/00-start-here/do-not-reimplement.md`` |
| Where code belongs | ``docs/00-start-here/code-placement-matrix.md`` |
| Architecture rules | ``docs/architecture/`` |
| REST patterns | ``docs/api/`` |
| Persistence & Messaging | ``docs/messaging/`` |
| Security rules | ``docs/security/`` |
| Testing strategy | ``docs/testing/`` |
| Step-by-step recipes | ``docs/recipes/`` |
| AI-specific contracts | ``docs/ai-development/ai-coding-rules.md`` |

---

## SERVICE CONSTRAINT

This is the **__SERVICE_NAME__** business service. The following MUST NOT enter this service:
- Platform infrastructure code that belongs in the golden template
- Business entities from other TutorNET services (use REST or events)
- Another service's Flyway migrations or JPA schema
- Actual secrets or credentials
'@

$ServiceAgentsMdContent = $ServiceAgentsMdContent.Replace('__SERVICE_NAME__', $HumanNameForAgents)

$Utf8NoBomForAgents = [System.Text.UTF8Encoding]::new($false)
[System.IO.File]::WriteAllText($ServiceAgentsMdPath, $ServiceAgentsMdContent, $Utf8NoBomForAgents)
Write-Success "Service AGENTS.md written at: $ServiceAgentsMdPath"

# ---------------------------------------------------------------------------
# Step 9b: Normalize Spotless formatting after package rename
# ---------------------------------------------------------------------------
# Package renaming changes import alphabetical order (e.g. com.company.* -> com.tutornet.*),
# which may violate Spotless import-ordering rules on a fresh clean verify.
# Running spotless:apply here persists canonical formatting into source so that
# the generated service passes spotless:check on a clean build without a prior apply step.

Write-Step "Running Spotless formatting normalization (mvn spotless:apply) ..."

Push-Location -LiteralPath $TargetDir
try {
    if ([System.IO.Path]::DirectorySeparatorChar -eq '\') {
        & .\mvnw.cmd -B -ntp spotless:apply
    } else {
        & chmod +x ./mvnw

        if ($LASTEXITCODE -ne 0) {
            Write-Fail "Unable to make Maven Wrapper executable."
        }

        & ./mvnw -B -ntp spotless:apply
    }

    if ($LASTEXITCODE -ne 0) {
        Write-Fail "Spotless normalization failed with exit code $LASTEXITCODE. The generated source was not created."
    }
} finally {
    Pop-Location
}

# spotless:apply creates target/; generated services must start without build output.
$SpotlessTargetDir = Join-Path $TargetDir 'target'
if (Test-Path -LiteralPath $SpotlessTargetDir) {
    Remove-Item -LiteralPath $SpotlessTargetDir -Recurse -Force
}

Write-Success "Spotless normalization complete — generated source is canonically formatted."
Write-Success "Spotless build output removed — generated service starts without target/."

# ---------------------------------------------------------------------------
# Step 10: Verify minimum viable structure
# ---------------------------------------------------------------------------

Write-Step "Verifying minimum viable structure ..."

$RequiredPaths = @(
    'pom.xml'
    'mvnw'
    'mvnw.cmd'
    "src/main/java/$PackagePath"
    'src/main/resources/application.yml'
    'src/main/resources/db/migration/core/V1__init_core.sql'
)

$Missing = @()
foreach ($Rel in $RequiredPaths) {
    $Full = Join-Path $TargetDir $Rel
    if (-not (Test-Path $Full)) {
        $Missing += $Rel
    }
}

if ($Missing.Count -gt 0) {
    Write-Host ""
    Write-Host "  WARNING: The following expected paths were not found after instantiation:" -ForegroundColor Yellow
    $Missing | ForEach-Object { Write-Host "    - $_" -ForegroundColor Yellow }
    Write-Host "  Review the service directory manually before building." -ForegroundColor Yellow
} else {
    Write-Success "Minimum viable structure verified."
}

# ---------------------------------------------------------------------------
# Done
# ---------------------------------------------------------------------------

Write-Host ""
Write-Host "=== Service Created Successfully ===" -ForegroundColor Green
Write-Host ""
Write-Host "  Location : $TargetDir"
Write-Host ""
Write-Host "Next steps:"
Write-Host "  1. Open the service in your IDE: $TargetDir"
Write-Host "  2. Review pom.xml — update groupId if needed (currently: com.company)"
Write-Host "  3. Add service-owned business Flyway migrations:"
Write-Host "       src/main/resources/db/migration/<context>/"
Write-Host "  4. Implement domain / application / adapter layers"
Write-Host "  5. Select and enable optional capabilities in application.yml:"
Write-Host "       platform.idempotency.enabled=true"
Write-Host "       platform.messaging.outbox.enabled=true"
Write-Host "       platform.messaging.inbox.enabled=true"
Write-Host "       platform.cache.enabled=true"
Write-Host "       platform.messaging.kafka.enabled=true"
Write-Host "  6. Add tests"
Write-Host "  7. Verify the build:"
Write-Host "       cd $TargetDir"

if ([System.IO.Path]::DirectorySeparatorChar -eq '\') {
    Write-Host "       .\mvnw.cmd -U -B -ntp clean verify"
} else {
    Write-Host "       ./mvnw -U -B -ntp clean verify"
}
Write-Host ""
Write-Host "  Do NOT add production business schema to the golden template."
Write-Host "  Do NOT enable optional capabilities unless explicitly required."
Write-Host ""
