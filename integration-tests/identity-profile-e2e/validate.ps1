param(
    [Parameter(Mandatory = $true)] [string]$JUnitPath,
    [Parameter(Mandatory = $true)] [string]$CiSafeDirectory,
    [string[]]$Secrets = @(),
    [string]$SecretsJson,
    [string]$SecretsJsonBase64,
    [switch]$ValidateOnly
)

$ErrorActionPreference = 'Stop'
if ($SecretsJsonBase64) {
    $SecretsJson = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($SecretsJsonBase64))
}
if ($SecretsJson) { $Secrets = @($SecretsJson | ConvertFrom-Json) }

$RequiredA04Tests = @(
    'test_harness_isolated_and_loopback_bound',
    'test_runner_has_bounded_cleanup_and_no_production_flags',
    'test_suite_asserts_real_service_processes',
    'test_real_identity_outbox_kafka_profile_pending_and_onboarding',
    'test_legacy_and_replay_are_idempotent_and_never_downgrade',
    'test_invalid_event_goes_to_real_dlt_without_profile_creation',
    'test_profile_postgres_outage_recovery_retry_exhaustion_and_redrive',
    'test_profile_jvm_restart_resumes_pending_event_once',
    'test_failed_identity_registration_has_no_downstream_profile',
    'test_security_boundaries_and_no_public_pending_profile',
    'test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile'
)

function Get-A04JUnitStats([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "JUnit XML is missing: $Path"
    }
    try {
        [xml]$document = Get-Content -LiteralPath $Path -Raw
    } catch {
        throw "JUnit XML is malformed: $Path; $($_.Exception.Message)"
    }
    $cases = @($document.SelectNodes('//testcase'))
    if ($null -eq $cases) { throw "JUnit XML has no testcase elements: $Path" }
    $failures = @($cases | Where-Object { $null -ne $_.SelectSingleNode('failure') }).Count
    $errors = @($cases | Where-Object { $null -ne $_.SelectSingleNode('error') }).Count
    $skipped = @($cases | Where-Object { $null -ne $_.SelectSingleNode('skipped') }).Count
    $names = @($cases | ForEach-Object { [string]$_.name })
    [pscustomobject]@{
        Total = $cases.Count
        Passed = $cases.Count - $failures - $errors - $skipped
        Failed = $failures
        Errors = $errors
        Skipped = $skipped
        Names = $names
    }
}

function Assert-A04JUnit([string]$Path) {
    $stats = Get-A04JUnitStats $Path
    if ($stats.Skipped -gt 0) { throw "A04 JUnit contains skipped tests: $($stats.Skipped)" }
    if ($stats.Failed -gt 0) { throw "A04 JUnit contains failed tests: $($stats.Failed)" }
    if ($stats.Errors -gt 0) { throw "A04 JUnit contains test errors: $($stats.Errors)" }
    $missing = @($RequiredA04Tests | Where-Object { $_ -notin $stats.Names })
    if ($missing.Count -gt 0) { throw "Required A04 tests are missing: $($missing -join ', ')" }
    if ($stats.Total -lt $RequiredA04Tests.Count) { throw "A04 JUnit executed $($stats.Total) tests; at least $($RequiredA04Tests.Count) are required" }
    Write-Host "A04 JUnit: tests=$($stats.Total) passed=$($stats.Passed) failed=$($stats.Failed) errors=$($stats.Errors) skipped=$($stats.Skipped)"
    return $stats
}

function Redact-A04Log([string]$Content, [string[]]$ConfiguredSecrets) {
    $result = $Content
    foreach ($secret in $ConfiguredSecrets) {
        if (-not [string]::IsNullOrEmpty($secret)) { $result = $result.Replace($secret, '[REDACTED]') }
    }
    $result = [regex]::Replace($result, '(?i)-----BEGIN (?:RSA )?PRIVATE KEY-----.*?-----END (?:RSA )?PRIVATE KEY-----', '[REDACTED_PRIVATE_KEY]', [Text.RegularExpressions.RegexOptions]::Singleline)
    $result = [regex]::Replace($result, '(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}(?![A-Za-z0-9_-])', '[REDACTED_JWT]')
    return $result
}

function Assert-A04SafeArtifacts([string]$Directory) {
    if (-not (Test-Path -LiteralPath $Directory -PathType Container)) { throw "Sanitized artifact directory is missing: $Directory" }
    $files = @(Get-ChildItem -LiteralPath $Directory -File -Recurse)
    foreach ($file in $files) {
        if ($file.Name -match '(?i)private|secret|token|credential|password') { throw "Sensitive artifact filename is not allowed: $($file.FullName)" }
        $content = Get-Content -LiteralPath $file.FullName -Raw
        if ($content -match '-----BEGIN .*PRIVATE KEY-----') { throw "Private key detected in sanitized artifact: $($file.FullName)" }
        if ($content -match '(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}(?![A-Za-z0-9_-])') { throw "JWT detected in sanitized artifact: $($file.FullName)" }
        if ($content -match '(?im)(?:password|secret|access[_-]?token|refresh[_-]?token|client[_-]?secret|authorization)\s*[:=]\s*(?!\[REDACTED[^\]]*\])[A-Za-z0-9_./+=:-]{8,}') { throw "Credential-like value detected in sanitized artifact: $($file.FullName)" }
    }
}

function Export-A04CiSafeArtifacts([string]$JUnit, [string]$Directory, [string]$SourceArtifacts, [string[]]$ConfiguredSecrets) {
    if (Test-Path -LiteralPath $Directory) { Remove-Item -LiteralPath $Directory -Recurse -Force }
    New-Item -ItemType Directory -Force -Path (Join-Path $Directory 'logs') | Out-Null
    $stats = $null
    $junitError = $null
    try {
        $stats = Get-A04JUnitStats $JUnit
        $sanitizedJUnit = Redact-A04Log (Get-Content -LiteralPath $JUnit -Raw) $ConfiguredSecrets
        Set-Content -LiteralPath (Join-Path $Directory 'junit.xml') -Value $sanitizedJUnit -Encoding UTF8
    } catch {
        $junitError = $_.Exception.Message
    }
    $summary = @('# A04 sanitized evidence')
    if ($stats) {
        $summary += "tests=$($stats.Total) passed=$($stats.Passed) failed=$($stats.Failed) errors=$($stats.Errors) skipped=$($stats.Skipped)"
    } else {
        $summary += "junitStatus=unavailable; $junitError"
    }
    $summary += "generatedUtc=$([DateTime]::UtcNow.ToString('o'))"
    $summary = $summary -join [Environment]::NewLine
    Set-Content -LiteralPath (Join-Path $Directory 'summary.md') -Value $summary -Encoding UTF8
    foreach ($name in @('identity-service.stdout.log', 'identity-service.stderr.log', 'profile-service.stdout.log', 'profile-service.stderr.log')) {
        $source = Join-Path $SourceArtifacts $name
        if (Test-Path -LiteralPath $source -PathType Leaf) {
            $safeName = Join-Path (Join-Path $Directory 'logs') $name
            Set-Content -LiteralPath $safeName -Value (Redact-A04Log (Get-Content -LiteralPath $source -Raw) $ConfiguredSecrets) -Encoding UTF8
        }
    }
    $recoveryEvidence = Join-Path $SourceArtifacts 'evidence/kafka-outage-recovery.json'
    if (Test-Path -LiteralPath $recoveryEvidence -PathType Leaf) {
        New-Item -ItemType Directory -Force -Path (Join-Path $Directory 'evidence') | Out-Null
        Copy-Item -LiteralPath $recoveryEvidence -Destination (Join-Path $Directory 'evidence/kafka-outage-recovery.json') -Force
    }
    Assert-A04SafeArtifacts $Directory
    if ($junitError) { throw $junitError }
    return $stats
}

if (-not $ValidateOnly) {
    try {
        $stats = Export-A04CiSafeArtifacts $JUnitPath $CiSafeDirectory (Split-Path -Parent $CiSafeDirectory) $Secrets
        Assert-A04JUnit $JUnitPath | Out-Null
    } catch {
        if ($_.Exception.Message -match 'detected in sanitized artifact|Sensitive artifact filename') {
            if (Test-Path -LiteralPath $CiSafeDirectory) { Remove-Item -LiteralPath $CiSafeDirectory -Recurse -Force }
        }
        throw
    }
} else {
    Assert-A04JUnit $JUnitPath | Out-Null
    Assert-A04SafeArtifacts $CiSafeDirectory
}
