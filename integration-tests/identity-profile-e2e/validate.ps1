param(
    [string]$JUnitPath,
    [string]$CiSafeDirectory,
    [string[]]$Secrets = @(),
    [string]$SecretsJson,
    [string]$SecretsJsonBase64,
    [switch]$ValidateOnly,
    [switch]$CaptureStartupDiagnostics,
    [ValidateSet('Identity', 'Profile')] [string]$FailedComponent,
    [string]$OutputPath,
    [string]$StartupDiagnosticPath,
    [string]$IdentityStdoutPath,
    [string]$IdentityStderrPath,
    [string]$ProfileStdoutPath,
    [string]$ProfileStderrPath
)

$ErrorActionPreference = 'Stop'
if ($SecretsJsonBase64) {
    $SecretsJson = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($SecretsJsonBase64))
}
if ($SecretsJson) { $Secrets = @($SecretsJson | ConvertFrom-Json) }

$RequiredA04Tests = @(
    'test_harness_isolated_and_loopback_bound',
    'test_runner_has_bounded_cleanup_and_no_production_flags',
    'test_profile_startup_regression_receipt_records_real_negative_and_positive_processes',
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

function Get-A04StartupComponentDiagnostic([string]$Name, [string[]]$LogPaths) {
    $available = $false
    $lines = @()
    foreach ($path in $LogPaths) {
        if (Test-Path -LiteralPath $path -PathType Leaf) {
            $available = $true
            $lines += Get-Content -LiteralPath $path -Tail 500
        }
    }

    $semanticLines = [System.Collections.Generic.List[string]]::new()
    foreach ($line in $lines) {
        $semanticLines.Add($line)
        if ($line.TrimStart().StartsWith('{')) {
            try {
                $record = $line | ConvertFrom-Json
                foreach ($property in @('message', 'stack_trace', 'stackTrace', 'exception', 'thrown')) {
                    $value = $record.PSObject.Properties[$property]?.Value
                    if ($value -is [string] -and -not [string]::IsNullOrWhiteSpace($value)) {
                        foreach ($fragment in ($value -split '\r?\n')) {
                            if (-not [string]::IsNullOrWhiteSpace($fragment)) { $semanticLines.Add($fragment) }
                        }
                    }
                }
                if ($record.error) {
                    foreach ($property in @('type', 'message', 'stack_trace', 'stackTrace')) {
                        $value = $record.error.PSObject.Properties[$property]?.Value
                        if ($value -is [string] -and -not [string]::IsNullOrWhiteSpace($value)) {
                            foreach ($fragment in ($value -split '\r?\n')) {
                                if (-not [string]::IsNullOrWhiteSpace($fragment)) { $semanticLines.Add($fragment) }
                            }
                        }
                    }
                }
            } catch {
                # Preserve the raw line; malformed log records are handled by the
                # existing conservative allowlists below.
            }
        }
    }

    $exceptionClasses = [System.Collections.Generic.List[string]]::new()
    $stackContext = [System.Collections.Generic.List[string]]::new()
    foreach ($line in $semanticLines) {
        if ($line -match '(?:Caused by:\s*|Exception in thread "[^"]+"\s+|^\s*)([A-Za-z_][A-Za-z0-9_.$]*(?:Exception|Error))(?=:|\s|$)') {
            $className = $Matches[1]
            if ($className -match '^(?:[A-Za-z_][A-Za-z0-9_$]*\.)+[A-Za-z_][A-Za-z0-9_$]*(?:Exception|Error)$' -and $className -notin $exceptionClasses) {
                $exceptionClasses.Add($className)
            }
        }
        if ($line -match '^\s*at ((?:[A-Za-z_$][A-Za-z0-9_$]*\.)+[A-Za-z_$][A-Za-z0-9_$]*)\(([^()\r\n]{1,120})\)\s*$') {
            $className = $Matches[1]
            $location = $Matches[2]
            if ($className -match '^(?:com\.tutornet\.|org\.springframework\.|org\.apache\.kafka\.|org\.hibernate\.|java\.|javax\.|jakarta\.)' -and
                $location -match '^(?:[A-Za-z0-9_$.-]+\.java:\d+|Native Method|Unknown Source)$') {
                $frame = "$className($location)"
                if ($frame -notin $stackContext) { $stackContext.Add($frame) }
            }
        }
    }

    [pscustomobject]@{
        name = $Name
        logAvailable = $available
        startupFailed = [bool]($semanticLines -match 'APPLICATION FAILED TO START')
        startupComplete = [bool]($semanticLines -match '^.*Started [A-Za-z0-9_.$]+ in [0-9.]+ seconds.*$')
        exceptionClasses = @($exceptionClasses | Select-Object -First 8)
        stackContext = @($stackContext | Select-Object -First 12)
    }
}

function New-A04StartupDiagnostic([string]$Component, [string]$IdentityOut, [string]$IdentityErr, [string]$ProfileOut, [string]$ProfileErr) {
    [pscustomobject]@{
        schemaVersion = 1
        failedComponent = $Component
        components = @(
            (Get-A04StartupComponentDiagnostic 'Identity' @($IdentityOut, $IdentityErr)),
            (Get-A04StartupComponentDiagnostic 'Profile' @($ProfileOut, $ProfileErr))
        )
    }
}

function Assert-A04StartupDiagnostic([string]$Path) {
    try {
        $document = Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json
    } catch {
        throw 'A04 startup diagnostic is malformed'
    }
    $rootProperties = @($document.PSObject.Properties.Name | Sort-Object)
    if (($rootProperties -join ',') -ne 'components,failedComponent,schemaVersion' -or
        $document.schemaVersion -ne 1 -or $document.failedComponent -notin @('Identity', 'Profile')) {
        throw 'A04 startup diagnostic has an invalid schema'
    }
    if (@($document.components).Count -ne 2) { throw 'A04 startup diagnostic has an invalid component list' }
    $componentNames = @($document.components | ForEach-Object { [string]$_.name } | Sort-Object)
    if (($componentNames -join ',') -ne 'Identity,Profile') { throw 'A04 startup diagnostic has an invalid component list' }
    foreach ($component in $document.components) {
        $properties = @($component.PSObject.Properties.Name | Sort-Object)
        if (($properties -join ',') -ne 'exceptionClasses,logAvailable,name,stackContext,startupComplete,startupFailed' -or
            $component.name -notin @('Identity', 'Profile') -or
            $component.logAvailable -isnot [bool] -or $component.startupComplete -isnot [bool] -or
            $component.startupFailed -isnot [bool] -or
            $component.exceptionClasses.Count -gt 8 -or $component.stackContext.Count -gt 12) {
            throw 'A04 startup diagnostic contains an invalid component record'
        }
        foreach ($className in $component.exceptionClasses) {
            if ($className -notmatch '^(?:[A-Za-z_][A-Za-z0-9_$]*\.)+[A-Za-z_][A-Za-z0-9_$]*(?:Exception|Error)$') {
                throw 'A04 startup diagnostic contains an invalid exception class'
            }
        }
        foreach ($frame in $component.stackContext) {
            if ($frame -notmatch '^(?:com\.tutornet\.|org\.springframework\.|org\.apache\.kafka\.|org\.hibernate\.|java\.|javax\.|jakarta\.)[A-Za-z0-9_.$]+\((?:[A-Za-z0-9_$.-]+\.java:\d+|Native Method|Unknown Source)\)$') {
                throw 'A04 startup diagnostic contains an invalid stack frame'
            }
        }
    }
}

function Assert-A04ProfileStartupRegression([string]$Path) {
    try { $document = Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json } catch { throw 'A04 Profile startup regression receipt is malformed' }
    $rootProperties = @($document.PSObject.Properties.Name | Sort-Object)
    $negativeProperties = @($document.negativeControl.PSObject.Properties.Name | Sort-Object)
    $fixedProperties = @($document.fixedProcess.PSObject.Properties.Name | Sort-Object)
    if (($rootProperties -join ',') -ne 'fixedProcess,negativeControl,schemaVersion' -or
        ($negativeProperties -join ',') -ne 'exceptionClass,expectedKafkaValidatorFailure,processExited,stackFrame' -or
        ($fixedProperties -join ',') -ne 'activeProfile,healthStatus,jwtIssuerConfigured,kafkaSecurityProtocol,securityMode' -or
        $document.schemaVersion -ne 1 -or
        $document.negativeControl.processExited -isnot [bool] -or -not $document.negativeControl.processExited -or
        $document.negativeControl.expectedKafkaValidatorFailure -isnot [bool] -or -not $document.negativeControl.expectedKafkaValidatorFailure -or
        $document.negativeControl.exceptionClass -ne 'com.tutornet.profile.platform.web.error.ConfigurationException' -or
        $document.negativeControl.stackFrame -ne 'com.tutornet.profile.platform.configuration.StartupConfigurationValidator.validateKafkaSecurity' -or
        $document.fixedProcess.healthStatus -ne 200 -or $document.fixedProcess.activeProfile -ne 'test' -or
        $document.fixedProcess.securityMode -ne 'JWT' -or $document.fixedProcess.jwtIssuerConfigured -isnot [bool] -or
        -not $document.fixedProcess.jwtIssuerConfigured -or $document.fixedProcess.kafkaSecurityProtocol -ne 'PLAINTEXT') {
        throw 'A04 Profile startup regression receipt does not record the expected real-process behavior and security modes'
    }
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

function Export-A04CiSafeArtifacts([string]$JUnit, [string]$Directory, [string]$SourceArtifacts, [string[]]$ConfiguredSecrets, [string]$StartupDiagnostic) {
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

    if (-not [string]::IsNullOrWhiteSpace($StartupDiagnostic) -and (Test-Path -LiteralPath $StartupDiagnostic -PathType Leaf)) {
        Assert-A04StartupDiagnostic $StartupDiagnostic
        $safeEvidence = Join-Path $Directory 'evidence'
        New-Item -ItemType Directory -Force -Path $safeEvidence | Out-Null
        Copy-Item -LiteralPath $StartupDiagnostic -Destination (Join-Path $safeEvidence 'startup-diagnostics.json') -Force
    } else {
        foreach ($name in @('identity-service.stdout.log', 'identity-service.stderr.log', 'profile-service.stdout.log', 'profile-service.stderr.log')) {
            $source = Join-Path $SourceArtifacts $name
            if (Test-Path -LiteralPath $source -PathType Leaf) {
                $safeName = Join-Path (Join-Path $Directory 'logs') $name
                Set-Content -LiteralPath $safeName -Value (Redact-A04Log (Get-Content -LiteralPath $source -Raw) $ConfiguredSecrets) -Encoding UTF8
            }
        }
    }
    $recoveryEvidence = Join-Path $SourceArtifacts 'evidence/kafka-outage-recovery.json'
    if (Test-Path -LiteralPath $recoveryEvidence -PathType Leaf) {
        New-Item -ItemType Directory -Force -Path (Join-Path $Directory 'evidence') | Out-Null
        Copy-Item -LiteralPath $recoveryEvidence -Destination (Join-Path $Directory 'evidence/kafka-outage-recovery.json') -Force
    }
    $profileStartupEvidence = Join-Path $SourceArtifacts 'evidence/profile-startup-regression.json'
    if (Test-Path -LiteralPath $profileStartupEvidence -PathType Leaf) {
        Assert-A04ProfileStartupRegression $profileStartupEvidence
        New-Item -ItemType Directory -Force -Path (Join-Path $Directory 'evidence') | Out-Null
        Copy-Item -LiteralPath $profileStartupEvidence -Destination (Join-Path $Directory 'evidence/profile-startup-regression.json') -Force
    }
    Assert-A04SafeArtifacts $Directory
    if ($junitError) { throw $junitError }
    return $stats
}

if (-not $ValidateOnly) {
    if ($CaptureStartupDiagnostics) {
        if ([string]::IsNullOrWhiteSpace($OutputPath) -or $FailedComponent -notin @('Identity', 'Profile')) {
            throw 'A04 startup diagnostic capture requires an output path and failed component'
        }
        $diagnostic = New-A04StartupDiagnostic $FailedComponent $IdentityStdoutPath $IdentityStderrPath $ProfileStdoutPath $ProfileStderrPath
        $diagnostic | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $OutputPath -Encoding UTF8
        Assert-A04StartupDiagnostic $OutputPath
        return
    }
    if ([string]::IsNullOrWhiteSpace($JUnitPath) -or [string]::IsNullOrWhiteSpace($CiSafeDirectory)) {
        throw 'JUnitPath and CiSafeDirectory are required for A04 validation'
    }
    try {
        $stats = Export-A04CiSafeArtifacts $JUnitPath $CiSafeDirectory (Split-Path -Parent $CiSafeDirectory) $Secrets $StartupDiagnosticPath
        Assert-A04JUnit $JUnitPath | Out-Null
    } catch {
        if ($_.Exception.Message -match 'detected in sanitized artifact|Sensitive artifact filename|startup diagnostic') {
            if (Test-Path -LiteralPath $CiSafeDirectory) { Remove-Item -LiteralPath $CiSafeDirectory -Recurse -Force }
        }
        throw
    }
} else {
    Assert-A04JUnit $JUnitPath | Out-Null
    Assert-A04SafeArtifacts $CiSafeDirectory
}
