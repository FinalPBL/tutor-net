[CmdletBinding()]
param(
    [switch]$TeardownOwnedRuntime
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$here = $PSScriptRoot
$artifacts = if ([string]::IsNullOrWhiteSpace($env:A04_ARTIFACTS_DIR)) { Join-Path $here 'artifacts' } else { [IO.Path]::GetFullPath($env:A04_ARTIFACTS_DIR) }
$ciSafe = Join-Path $artifacts 'ci-safe'
$startupDiagnostic = Join-Path $artifacts 'evidence/startup-diagnostics.json'
$validator = Join-Path $here 'validate.ps1'
$keys = Join-Path $artifacts 'keys'
$compose = Join-Path $here 'compose.yaml'
$composeOverride = $env:A04_COMPOSE_OVERRIDE
$skipBuild = $env:A04_SKIP_BUILD -eq 'true'
$runtimeId = if ([string]::IsNullOrWhiteSpace($env:A04_RUNTIME_ID)) { 'tutornet-a04-local-integration' } else { $env:A04_RUNTIME_ID }
$identityDbPort = if ([string]::IsNullOrWhiteSpace($env:A04_IDENTITY_DB_PORT)) { '15432' } else { $env:A04_IDENTITY_DB_PORT }
$profileDbPort = if ([string]::IsNullOrWhiteSpace($env:A04_PROFILE_DB_PORT)) { '15433' } else { $env:A04_PROFILE_DB_PORT }
$kafkaPort = if ([string]::IsNullOrWhiteSpace($env:A04_KAFKA_PORT)) { '19094' } else { $env:A04_KAFKA_PORT }
$smtpPort = if ([string]::IsNullOrWhiteSpace($env:A04_SMTP_PORT)) { '11025' } else { $env:A04_SMTP_PORT }
$mailpitPort = if ([string]::IsNullOrWhiteSpace($env:A04_MAILPIT_PORT)) { '18025' } else { $env:A04_MAILPIT_PORT }
$minioPort = if ([string]::IsNullOrWhiteSpace($env:A04_MINIO_PORT)) { '19000' } else { $env:A04_MINIO_PORT }
$identityAppPort = if ([string]::IsNullOrWhiteSpace($env:A04_IDENTITY_APP_PORT)) { '18080' } else { $env:A04_IDENTITY_APP_PORT }
$profileAppPort = if ([string]::IsNullOrWhiteSpace($env:A04_PROFILE_APP_PORT)) { '18083' } else { $env:A04_PROFILE_APP_PORT }
$identityJar = Join-Path $artifacts 'identity-service.jar'
$profileJar = Join-Path $artifacts 'profile-service.jar'
$identityOut = Join-Path $artifacts 'identity-service.stdout.log'
$identityErr = Join-Path $artifacts 'identity-service.stderr.log'
$profileOut = Join-Path $artifacts 'profile-service.stdout.log'
$profileErr = Join-Path $artifacts 'profile-service.stderr.log'
$composeProject = if ([string]::IsNullOrWhiteSpace($env:A04_COMPOSE_PROJECT)) { $runtimeId + '-' + $PID } else { $env:A04_COMPOSE_PROJECT }
$skipComposeStart = $env:A04_SKIP_COMPOSE_START -eq 'true'
$composeArgs = @('-p', $composeProject, '-f', $compose)
if (-not [string]::IsNullOrWhiteSpace($composeOverride)) { $composeArgs += @('-f', $composeOverride) }
$identityProcess = $null
$profileProcess = $null
$profileNegativeProcess = $null
$composeStarted = $false
$testLocationPushed = $false
$environmentNames = @(
    'A04_ARTIFACTS_DIR', 'A04_COMPOSE_FILE', 'A04_COMPOSE_PROJECT', 'A04_EVIDENCE_DIR', 'A04_IDENTITY_URL', 'A04_ISSUER',
    'A04_KAFKA', 'A04_MAILPIT_URL', 'A04_PROFILE_JAR', 'A04_PROFILE_PID', 'A04_PROFILE_STDERR',
    'A04_PROFILE_STDOUT', 'A04_PROFILE_URL', 'APP_PORT', 'AWS_ACCESS_KEY_ID', 'AWS_ENDPOINT_URL_S3',
    'AWS_SECRET_ACCESS_KEY', 'COMPOSE_PROJECT_NAME', 'DB_PASSWORD',
    'DB_URL', 'DB_USERNAME', 'IDENTITY_AUDIENCE', 'IDENTITY_AUTH_ENABLED', 'IDENTITY_AUTH_ISSUER',
    'IDENTITY_AUTH_MAIL_FROM', 'IDENTITY_BASE_URL', 'IDENTITY_CLIENT_ID', 'IDENTITY_CLIENT_SECRET',
    'IDENTITY_INTEGRATION_CLIENT_ID', 'IDENTITY_INTEGRATION_ENABLED', 'IDENTITY_INTEGRATION_SECRET_HASH',
    'IDENTITY_ISSUER', 'IDENTITY_JWKS_URI', 'IDENTITY_KEY_ID', 'IDENTITY_MAIL_ENCRYPTION_KEY',
    'IDENTITY_PRIVATE_KEY', 'IDENTITY_PROVISIONING_ENABLED', 'IDENTITY_PUBLIC_KEY', 'IDENTITY_RESET_URL',
    'IDENTITY_VERIFICATION_URL', 'JWT_ISSUER_URI', 'KAFKA_BOOTSTRAP_SERVERS', 'KAFKA_SECURITY_PROTOCOL',
    'MINIO_ACCESS_KEY', 'MINIO_BUCKET', 'MINIO_ENDPOINT', 'MINIO_PUBLIC_ENDPOINT', 'MINIO_SECRET_KEY',
    'PLATFORM_MESSAGING_KAFKA_ENABLED', 'PLATFORM_MESSAGING_OUTBOX_ENABLED', 'PLATFORM_SECURITY_MODE',
    'PROFILE_READER_CLIENT_ID', 'PROFILE_STORAGE_BUCKET', 'SMTP_HOST', 'SMTP_PORT', 'SPRING_PROFILES_ACTIVE'
)
$environmentBefore = @{}
foreach ($name in $environmentNames) {
    $item = Get-Item "Env:$name" -ErrorAction SilentlyContinue
    $environmentBefore[$name] = if ($null -eq $item) { $null } else { $item.Value }
}

function Test-IsWindowsPlatform {
    $isWindowsVariable = Get-Variable IsWindows -ErrorAction SilentlyContinue
    if ($isWindowsVariable) { return [bool]$isWindowsVariable.Value }
    return $env:OS -eq 'Windows_NT'
}

function Invoke-MavenPackage([string]$servicePath, [string]$serviceName) {
    Push-Location $servicePath
    try {
        $wrapper = if (Test-IsWindowsPlatform) { Join-Path (Get-Location) 'mvnw.cmd' } else { Join-Path (Get-Location) 'mvnw' }
        if (-not (Test-Path -LiteralPath $wrapper -PathType Leaf)) {
            throw "Maven wrapper is missing for ${serviceName}: $wrapper"
        }
        if (Test-IsWindowsPlatform) {
            & $wrapper -B -ntp -DskipTests package
        } else {
            if (-not (Get-Command bash -ErrorAction SilentlyContinue)) { throw 'bash is required to run the Maven wrapper on Linux' }
            & bash $wrapper -B -ntp -DskipTests package
        }
        if ($LASTEXITCODE -ne 0) { throw "$serviceName build failed" }
    } finally {
        Pop-Location
    }
}

function Get-PowerShellExecutable {
    if (Get-Command pwsh -ErrorAction SilentlyContinue) { return 'pwsh' }
    if ((Test-IsWindowsPlatform) -and (Get-Command powershell.exe -ErrorAction SilentlyContinue)) { return 'powershell.exe' }
    throw 'PowerShell executable not found; expected pwsh or powershell.exe'
}

function Stop-TrackedProcess([System.Diagnostics.Process]$process) {
    if ($null -eq $process) { return }
    try {
        if (-not $process.HasExited) {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
            $process.WaitForExit(10000)
        }
    } catch {
        Write-Warning "Failed to stop process $($process.Id): $($_.Exception.Message)"
    }
}

function Write-RuntimeOwnershipReceipt([string]$status) {
    $evidenceDirectory = Join-Path $artifacts 'evidence'
    New-Item -ItemType Directory -Force -Path $evidenceDirectory | Out-Null
    $containers = @()
    if ($composeStarted -or $skipComposeStart) {
        $containers = @(& docker compose @composeArgs ps -aq 2>$null | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | ForEach-Object { $_.Trim() })
    }
    [pscustomobject]@{
        schemaVersion = 1
        status = $status
        composeProject = $composeProject
        composeFiles = @($compose, $composeOverride) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
        resourceOwnership = if ($skipComposeStart) { 'REFERENCED_EXISTING' } else { 'OWNED' }
        ownedProcessIds = @($identityProcess, $profileProcess, $profileNegativeProcess) | Where-Object { $null -ne $_ } | ForEach-Object { $_.Id }
        ownedContainerIds = $containers
        teardownRequested = [bool]$TeardownOwnedRuntime
    } | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $evidenceDirectory 'runtime-ownership.json') -Encoding utf8
}

function Wait-Http($url, $seconds = 120) {
    $deadline = (Get-Date).AddSeconds($seconds)
    do {
        try { if ((Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 2).StatusCode -eq 200) { return } } catch {}
        Start-Sleep -Seconds 1
    } while ((Get-Date) -lt $deadline)
    throw "Timed out waiting for $url"
}

function Test-LoopbackPortAvailable([string]$port) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, [int]$port)
    try { $listener.Start(); return $true } catch { return $false } finally { $listener.Stop() }
}

function Wait-ApplicationHealth([ValidateSet('Identity', 'Profile')] [string]$component, [string]$url, [int]$seconds = 120) {
    try {
        Wait-Http $url $seconds
    } catch {
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $startupDiagnostic) | Out-Null
        $powerShellExecutable = Get-PowerShellExecutable
        & $powerShellExecutable -NoProfile -ExecutionPolicy Bypass -File $validator `
            -CaptureStartupDiagnostics `
            -FailedComponent $component `
            -OutputPath $startupDiagnostic `
            -IdentityStdoutPath $identityOut `
            -IdentityStderrPath $identityErr `
            -ProfileStdoutPath $profileOut `
            -ProfileStderrPath $profileErr
        if ($LASTEXITCODE -ne 0) { throw "A04 $component health wait failed; sanitized diagnostic capture failed" }
        throw "A04 $component health wait failed; sanitized startup diagnostics captured"
    }
}

function Wait-DatabaseTable([string]$service, [string]$username, [string]$database, [string]$table, $seconds = 120) {
    $deadline = (Get-Date).AddSeconds($seconds)
    do {
        $container = (& docker compose @composeArgs ps -q $service 2>$null | Select-Object -First 1).Trim()
        if (-not [string]::IsNullOrWhiteSpace($container)) {
            $tableName = (& docker exec $container psql -U $username -d $database -Atqc "select to_regclass('public.$table')" 2>$null | Select-Object -Last 1).Trim()
            if ($tableName -eq $table) { return }
        }
        Start-Sleep -Seconds 1
    } while ((Get-Date) -lt $deadline)
    throw "Timed out waiting for $service database table public.$table"
}

function ConvertTo-DerLength([int]$length) {
    if ($length -lt 128) { return [byte[]]@($length) }
    $bytes = New-Object System.Collections.Generic.List[byte]
    while ($length -gt 0) {
        $bytes.Insert(0, [byte]($length -band 0xff))
        $length = $length -shr 8
    }
    return [byte[]](@(0x80 -bor $bytes.Count) + $bytes.ToArray())
}

function Join-Bytes([object[]]$parts) {
    return [byte[]]($parts | ForEach-Object { $_ })
}

function ConvertTo-DerTlv([byte]$tag, [byte[]]$value) {
    return Join-Bytes @([byte[]]@($tag), (ConvertTo-DerLength $value.Length), $value)
}

function ConvertTo-DerInteger([byte[]]$value) {
    $value = [byte[]]($value | ForEach-Object { $_ })
    $first = 0
    while ($value.Length -gt 1 -and $value[$first] -eq 0) { $first++ }
    if ($first -gt 0) { $value = $value[$first..($value.Length - 1)] }
    if (($value[0] -band 0x80) -ne 0) { $value = Join-Bytes @([byte]0, $value) }
    return ConvertTo-DerTlv 0x02 $value
}

function ConvertTo-DerSequence([object[]]$parts) {
    return ConvertTo-DerTlv 0x30 (Join-Bytes $parts)
}

function ConvertTo-Pem([string]$type, [byte[]]$der) {
    $base64 = [Convert]::ToBase64String($der)
    $lines = for ($i = 0; $i -lt $base64.Length; $i += 64) {
        $base64.Substring($i, [Math]::Min(64, $base64.Length - $i))
    }
    return "-----BEGIN $type-----`r`n$($lines -join "`r`n")`r`n-----END $type-----`r`n"
}

function Write-RsaPemFiles([string]$privatePath, [string]$publicPath) {
    $rsa = [System.Security.Cryptography.RSA]::Create(2048)
    $p = $rsa.ExportParameters($true)
    $algorithm = [byte[]]@(0x30, 0x0d, 0x06, 0x09, 0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00)
    $privateKey = ConvertTo-DerSequence @(
        (ConvertTo-DerInteger ([byte[]]@(0))),
        (ConvertTo-DerInteger $p.Modulus),
        (ConvertTo-DerInteger $p.Exponent),
        (ConvertTo-DerInteger $p.D),
        (ConvertTo-DerInteger $p.P),
        (ConvertTo-DerInteger $p.Q),
        (ConvertTo-DerInteger $p.DP),
        (ConvertTo-DerInteger $p.DQ),
        (ConvertTo-DerInteger $p.InverseQ)
    )
    $privateInfo = ConvertTo-DerSequence @(
        (ConvertTo-DerInteger ([byte[]]@(0))),
        $algorithm,
        (ConvertTo-DerTlv 0x04 $privateKey)
    )
    $publicKey = ConvertTo-DerSequence @(
        (ConvertTo-DerInteger $p.Modulus),
        (ConvertTo-DerInteger $p.Exponent)
    )
    $publicInfo = ConvertTo-DerSequence @(
        $algorithm,
        (ConvertTo-DerTlv 0x03 (Join-Bytes @([byte]0, $publicKey)))
    )
    [IO.File]::WriteAllText($privatePath, (ConvertTo-Pem 'PRIVATE KEY' $privateInfo))
    [IO.File]::WriteAllText($publicPath, (ConvertTo-Pem 'PUBLIC KEY' $publicInfo))
}

try {
    New-Item -ItemType Directory -Force -Path $artifacts, $keys | Out-Null
    if (-not $skipBuild) {
        Invoke-MavenPackage (Join-Path $root 'services/identity-service') 'Identity'
        Invoke-MavenPackage (Join-Path $root 'services/profile-service') 'Profile'
        Copy-Item "$root/services/identity-service/target/*-SNAPSHOT.jar" $identityJar -Force
        Copy-Item "$root/services/profile-service/target/*-SNAPSHOT.jar" $profileJar -Force
    } elseif (-not (Test-Path -LiteralPath $identityJar -PathType Leaf) -or -not (Test-Path -LiteralPath $profileJar -PathType Leaf)) {
        throw 'A04_SKIP_BUILD=true requires previously verified identity/profile JAR artifacts'
    }

    Write-RsaPemFiles (Join-Path $keys 'private.pem') (Join-Path $keys 'public.pem')
    $serviceSecret = 'a04_profile_service_secret_2026_xxxxxxxxxxxx'
    $sha256 = [Security.Cryptography.SHA256]::Create()
    $hash = ([BitConverter]::ToString($sha256.ComputeHash([Text.Encoding]::UTF8.GetBytes($serviceSecret)))).Replace('-', '').ToLowerInvariant()
    $sha256.Dispose()

    if (-not $skipComposeStart) {
        & docker compose @composeArgs up -d --wait
        if ($LASTEXITCODE -ne 0) { throw 'Dependency startup failed' }
        $composeStarted = $true
    }

    $siloContainerId = & docker compose @composeArgs ps -q silo | Select-Object -First 1
    $siloContainer = if ($null -eq $siloContainerId) { '' } else { $siloContainerId.Trim() }
    if ([string]::IsNullOrWhiteSpace($siloContainer)) { throw 'A04 Silo container is unavailable for bucket setup' }
    $null = & docker exec $siloContainer sh -c 'mcli alias set local http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" && mcli mb --ignore-existing local/a04-profile'
    if ($LASTEXITCODE -ne 0) { throw 'A04 Profile storage bucket setup failed' }

    $env:DB_URL = "jdbc:postgresql://127.0.0.1:$identityDbPort/identity_e2e"; $env:DB_USERNAME = 'identity_e2e'; $env:DB_PASSWORD = 'identity_e2e_only'
    $env:KAFKA_BOOTSTRAP_SERVERS = "127.0.0.1:$kafkaPort"; $env:SMTP_HOST = '127.0.0.1'; $env:SMTP_PORT = $smtpPort; $env:APP_PORT = $identityAppPort
    $env:IDENTITY_AUTH_ENABLED = 'true'; $env:IDENTITY_AUTH_ISSUER = "http://127.0.0.1:$identityAppPort"; $env:IDENTITY_ISSUER = "http://127.0.0.1:$identityAppPort"; $env:IDENTITY_AUDIENCE = 'tutornet-api'; $env:IDENTITY_KEY_ID = 'a04-key'; $env:IDENTITY_AUTH_MAIL_FROM = 'identity@example.test'; $env:IDENTITY_VERIFICATION_URL = "http://127.0.0.1:$identityAppPort/test"; $env:IDENTITY_RESET_URL = "http://127.0.0.1:$identityAppPort/test"; $env:IDENTITY_PRIVATE_KEY = (Join-Path $keys 'private.pem'); $env:IDENTITY_PUBLIC_KEY = (Join-Path $keys 'public.pem'); $env:IDENTITY_MAIL_ENCRYPTION_KEY = 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA='; $env:IDENTITY_PROVISIONING_ENABLED = 'true'; $env:IDENTITY_INTEGRATION_ENABLED = 'true'; $env:IDENTITY_INTEGRATION_CLIENT_ID = 'profile-service'; $env:IDENTITY_INTEGRATION_SECRET_HASH = "{sha256}$hash"; $env:PLATFORM_SECURITY_MODE = 'PERMIT_ALL'; $env:PLATFORM_MESSAGING_KAFKA_ENABLED = 'true'; $env:PLATFORM_MESSAGING_OUTBOX_ENABLED = 'true'; $env:SPRING_PROFILES_ACTIVE = 'test'
    $identityProcess = Start-Process java -ArgumentList '-jar', $identityJar -RedirectStandardOutput $identityOut -RedirectStandardError $identityErr -PassThru

    $env:DB_URL = "jdbc:postgresql://127.0.0.1:$profileDbPort/profile_e2e"; $env:DB_USERNAME = 'profile_e2e'; $env:DB_PASSWORD = 'profile_e2e_only'; $env:APP_PORT = $profileAppPort; $env:KAFKA_BOOTSTRAP_SERVERS = "127.0.0.1:$kafkaPort"; $env:IDENTITY_BASE_URL = "http://127.0.0.1:$identityAppPort"; $env:IDENTITY_JWKS_URI = "http://127.0.0.1:$identityAppPort/.well-known/jwks.json"; $env:IDENTITY_ISSUER = "http://127.0.0.1:$identityAppPort"; $env:IDENTITY_AUDIENCE = 'tutornet-api'; $env:IDENTITY_CLIENT_ID = 'profile-service'; $env:IDENTITY_CLIENT_SECRET = $serviceSecret; $env:JWT_ISSUER_URI = "http://127.0.0.1:$identityAppPort"; $env:MINIO_ENDPOINT = "http://127.0.0.1:$minioPort"; $env:MINIO_PUBLIC_ENDPOINT = "http://127.0.0.1:$minioPort"; $env:MINIO_ACCESS_KEY = 'a04_minio'; $env:MINIO_SECRET_KEY = 'a04_minio_only_password'; $env:MINIO_BUCKET = 'a04-profile'; $env:PROFILE_STORAGE_BUCKET = 'a04-profile'; $env:AWS_ENDPOINT_URL_S3 = "http://127.0.0.1:$minioPort"; $env:AWS_ACCESS_KEY_ID = 'a04_minio'; $env:AWS_SECRET_ACCESS_KEY = 'a04_minio_only_password'; $env:PROFILE_READER_CLIENT_ID = 'profile-service'; $env:PLATFORM_SECURITY_MODE = 'JWT'; $env:PLATFORM_MESSAGING_KAFKA_ENABLED = 'true'; $env:PLATFORM_MESSAGING_OUTBOX_ENABLED = 'true'; $env:COMPOSE_PROJECT_NAME = $composeProject; $env:KAFKA_SECURITY_PROTOCOL = 'PLAINTEXT'
    if (-not (Test-LoopbackPortAvailable $profileAppPort)) { throw "A04 Profile loopback port $profileAppPort is already in use" }
    $negativeOut = Join-Path $artifacts 'profile-startup-negative.stdout.log'
    $negativeErr = Join-Path $artifacts 'profile-startup-negative.stderr.log'
    Remove-Item $negativeOut, $negativeErr -Force -ErrorAction SilentlyContinue
    Remove-Item Env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
    $profileNegativeProcess = Start-Process java -ArgumentList @(
        '-jar',
        $profileJar,
        '--spring.profiles.active=ci-negative',
        '--spring.kafka.properties.security.protocol=PLAINTEXT'
    ) -RedirectStandardOutput $negativeOut -RedirectStandardError $negativeErr -PassThru
    if (-not $profileNegativeProcess.WaitForExit(120000)) {
        Stop-TrackedProcess $profileNegativeProcess
        throw 'A04 Profile negative startup control did not exit within 120 seconds'
    }
    $profileNegativeProcess.Refresh()
    if ($profileNegativeProcess.ExitCode -eq 0) { throw 'A04 Profile negative startup control unexpectedly succeeded without the test profile' }
    $negativeLog = (@(Get-Content $negativeOut -ErrorAction SilentlyContinue) + @(Get-Content $negativeErr -ErrorAction SilentlyContinue)) -join "`n"
    if ($negativeLog -notmatch '(?:com\.tutornet\.[A-Za-z0-9_.$]*ConfigurationException)' -or $negativeLog -notmatch 'StartupConfigurationValidator\.validateKafkaSecurity') {
        throw 'A04 Profile negative startup control did not fail at the expected Kafka security validator'
    }

    $env:APP_PORT = $profileAppPort
    $env:SPRING_PROFILES_ACTIVE = 'test'
    $profileProcess = Start-Process java -ArgumentList '-jar', $profileJar -RedirectStandardOutput $profileOut -RedirectStandardError $profileErr -PassThru
    Wait-ApplicationHealth 'Identity' "http://127.0.0.1:$identityAppPort/actuator/health"
    Wait-ApplicationHealth 'Profile' "http://127.0.0.1:$profileAppPort/actuator/health"
    $profileStartupRegression = @{
        schemaVersion = 1
        negativeControl = @{ processExited = $true; expectedKafkaValidatorFailure = $true; exceptionClass = 'com.tutornet.profile.platform.web.error.ConfigurationException'; stackFrame = 'com.tutornet.profile.platform.configuration.StartupConfigurationValidator.validateKafkaSecurity' }
        fixedProcess = @{ healthStatus = 200; activeProfile = $env:SPRING_PROFILES_ACTIVE; securityMode = $env:PLATFORM_SECURITY_MODE; jwtIssuerConfigured = -not [string]::IsNullOrWhiteSpace($env:JWT_ISSUER_URI); kafkaSecurityProtocol = $env:KAFKA_SECURITY_PROTOCOL }
    } | ConvertTo-Json -Depth 4
    $evidenceDirectory = Join-Path $artifacts 'evidence'
    New-Item -ItemType Directory -Force -Path $evidenceDirectory | Out-Null
    [IO.File]::WriteAllText((Join-Path $evidenceDirectory 'profile-startup-regression.json'), $profileStartupRegression)
    Wait-DatabaseTable 'identity-postgres' 'identity_e2e' 'identity_e2e' 'platform_outbox_event'
    Wait-DatabaseTable 'profile-postgres' 'profile_e2e' 'profile_e2e' 'user_profiles'
    $env:A04_IDENTITY_URL = "http://127.0.0.1:$identityAppPort"; $env:A04_PROFILE_URL = "http://127.0.0.1:$profileAppPort"; $env:A04_KAFKA = "127.0.0.1:$kafkaPort"; $env:A04_ISSUER = "http://127.0.0.1:$identityAppPort"; $env:A04_MAILPIT_URL = "http://127.0.0.1:$mailpitPort"
    $env:A04_COMPOSE_PROJECT = $composeProject; $env:A04_COMPOSE_FILE = $compose; $env:A04_PROFILE_PID = [string]$profileProcess.Id; $env:A04_PROFILE_JAR = $profileJar; $env:A04_PROFILE_STDOUT = $profileOut; $env:A04_PROFILE_STDERR = $profileErr
    $env:A04_EVIDENCE_DIR = Join-Path $artifacts 'evidence'
    Push-Location $here
    $testLocationPushed = $true
    $python = if (Get-Command py -ErrorAction SilentlyContinue) { 'py' } else { 'python' }
    $pytestExit = 1
    $pytestError = $null
    try {
        & $python -m pytest tests --junitxml (Join-Path $artifacts 'junit.xml') -q
        $pytestExit = $LASTEXITCODE
    } catch {
        $pytestError = $_.Exception.Message
    }
    $sanitizerSecrets = @(
        $serviceSecret, 'identity_e2e_only', 'profile_e2e_only', 'a04_minio', 'a04_minio_only_password',
        'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=', $env:IDENTITY_PRIVATE_KEY, $env:IDENTITY_PUBLIC_KEY
    )
    $secretsJson = $sanitizerSecrets | ConvertTo-Json -Compress
    $secretsJsonBase64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($secretsJson))
    $powerShellExecutable = Get-PowerShellExecutable
    $validationExit = 1
    $validationError = $null
    try {
        & $powerShellExecutable -NoProfile -ExecutionPolicy Bypass -File $validator -JUnitPath (Join-Path $artifacts 'junit.xml') -CiSafeDirectory $ciSafe -SecretsJsonBase64 $secretsJsonBase64
        $validationExit = $LASTEXITCODE
    } catch {
        $validationError = $_.Exception.Message
    }
    if ($pytestExit -ne 0) {
        if ($pytestError) { throw "A04 pytest suite failed: $pytestError" }
        throw 'A04 pytest suite failed'
    }
    if ($validationError) { throw "A04 JUnit validation or artifact sanitization failed: $validationError" }
    if ($validationExit -ne 0) { throw 'A04 JUnit validation or artifact sanitization failed' }
} finally {
    if ($testLocationPushed) { Pop-Location -ErrorAction SilentlyContinue }
    if ($TeardownOwnedRuntime) {
        Stop-TrackedProcess $profileProcess
        Stop-TrackedProcess $profileNegativeProcess
        Stop-TrackedProcess $identityProcess
    } else {
        Write-RuntimeOwnershipReceipt 'PRESERVED'
    }
    foreach ($name in $environmentNames) {
        $value = $environmentBefore[$name]
        if ($null -eq $value) { Remove-Item "Env:$name" -ErrorAction SilentlyContinue } else { Set-Item "Env:$name" $value }
    }
    if ($TeardownOwnedRuntime -and $composeStarted) {
        & docker compose @composeArgs stop
        if ($LASTEXITCODE -ne 0) { Write-Warning 'A04 owned dependency stop failed' }
        Write-RuntimeOwnershipReceipt 'STOPPED'
    }
}
