[CmdletBinding()]
param(
    [string]$ResultsFile = (Join-Path $PSScriptRoot '.state\identity-profile-results.json'),
    [switch]$Execute,
    [int64]$MinFreeBytes = 536870912,
    [string]$RuntimeId = 'tutornet-a04-local-integration'
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$harness = Join-Path $root 'integration-tests\identity-profile-e2e'
$runner = Join-Path $harness 'run.ps1'
$compose = Join-Path $harness 'compose.yaml'
$override = Join-Path $harness 'compose.local-integration.override.yaml'
$checks = @(
    [pscustomobject]@{ id='E01'; name='identity-register-email-verify-login-jwt'; method='POST/GET'; path='/api/v1/auth/register, Mailpit verification, /api/v1/auth/login, /.well-known/jwks.json'; tableOrEntity='users, platform_outbox_event'; expectedStatus='pytest PASS'; expectedPersistence='identity user + outbox + profile projection'; sourceTests=@('test_real_identity_outbox_kafka_profile_pending_and_onboarding') },
    [pscustomobject]@{ id='E02'; name='profile-write-readback-and-object-storage'; method='PATCH/PUT/GET/DELETE'; path='/api/v1/profiles/me, /api/v1/profiles/me/avatar'; tableOrEntity='user_profiles'; expectedStatus='pytest PASS'; expectedPersistence='Profile DB read-after-write + Silo object'; sourceTests=@('test_real_identity_outbox_kafka_profile_pending_and_onboarding') },
    [pscustomobject]@{ id='E03'; name='identity-outbox-kafka-profile-projection'; method='DB/Kafka/GET'; path='platform_outbox_event -> Profile projection'; tableOrEntity='platform_outbox_event, user_profiles'; expectedStatus='pytest PASS'; expectedPersistence='published event + profile row'; sourceTests=@('test_real_identity_outbox_kafka_profile_pending_and_onboarding') },
    [pscustomobject]@{ id='E04'; name='kafka-recovery-and-replay-deduplication'; method='Kafka/DB'; path='outbox recovery, legacy/replay, DLT'; tableOrEntity='platform_outbox_event, user_profiles'; expectedStatus='pytest PASS'; expectedPersistence='recovery and idempotent projection'; sourceTests=@('test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile','test_legacy_and_replay_are_idempotent_and_never_downgrade') },
    [pscustomobject]@{ id='E05'; name='refresh-relogin'; method='POST'; path='/api/v1/auth/token/refresh'; tableOrEntity='identity refresh-token store'; expectedStatus='source contract required'; expectedPersistence='NOT_VERIFIED'; sourceTests=@() }
)

function Write-Result([string]$Overall, [string]$Execution, [string]$Reason, [object[]]$Evidence) {
    $result = [pscustomobject]@{
        schema='tutornet.local-e2e.identity-profile.v1'; source=(git -C $root rev-parse HEAD 2>$null)
        overall=$Overall; execution=$Execution; target='loopback-only-existing-identity-profile-harness'; reason=$Reason; checks=@($Evidence)
        note='This adapter delegates real registration, Mailpit, JWT, Profile DB/Silo, Kafka and recovery flows to integration-tests/identity-profile-e2e/run.ps1. It never treats fixture-manifest entries as seeded data.'
    }
    New-Item -ItemType Directory -Path (Split-Path -Parent $ResultsFile) -Force | Out-Null
    $result | ConvertTo-Json -Depth 30 | Set-Content -LiteralPath $ResultsFile -Encoding utf8
    $result | ConvertTo-Json -Depth 30 -Compress
}

foreach ($path in @($runner, $compose, $override)) { if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "IDENTITY_PROFILE_HARNESS_FILE_REQUIRED:$path" } }
if (-not $Execute) {
    $evidence = foreach ($check in $checks) {
        [pscustomobject]@{ id=$check.id; name=$check.name; action="$($check.method) $($check.path)"; method=$check.method; path=$check.path; expectedStatus=$check.expectedStatus; actualStatus=$null; status='BLOCKED'; tableOrEntity=$check.tableOrEntity; expectedPersistence=$check.expectedPersistence; actualPersistence='NOT_VERIFIED'; events='NOT_VERIFIED'; ui='NOT_APPLICABLE'; sourceTests=$check.sourceTests }
    }
    Write-Result 'BLOCKED' 'NOT_REQUESTED' 'Use -Execute only after disk/runtime approval; no service or compose mutation was requested.' $evidence
    exit 0
}
$drive = Get-PSDrive -Name ([IO.Path]::GetPathRoot($root).TrimEnd('\').TrimEnd(':'))
if ([int64]$drive.Free -lt $MinFreeBytes) {
    $evidence = foreach ($check in $checks) { [pscustomobject]@{ id=$check.id; name=$check.name; action="$($check.method) $($check.path)"; method=$check.method; path=$check.path; expectedStatus=$check.expectedStatus; actualStatus=$null; status='BLOCKED'; tableOrEntity=$check.tableOrEntity; expectedPersistence=$check.expectedPersistence; actualPersistence='NOT_VERIFIED'; events='NOT_VERIFIED'; ui='NOT_APPLICABLE'; sourceTests=$check.sourceTests } }
    Write-Result 'BLOCKED' 'NOT_STARTED' "FREE_DISK_GUARD:$([int64]$drive.Free):$MinFreeBytes" $evidence
    exit 0
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'DOCKER_CLI_REQUIRED' }
& docker info *> $null
if ($LASTEXITCODE -ne 0) { throw 'DOCKER_ENGINE_REQUIRED' }
$oldOverride=$env:A04_COMPOSE_OVERRIDE; $oldSkip=$env:A04_SKIP_BUILD; $oldRuntime=$env:A04_RUNTIME_ID
try {
    $env:A04_COMPOSE_OVERRIDE=$override; $env:A04_SKIP_BUILD='true'; $env:A04_RUNTIME_ID=$RuntimeId
    & $runner *> $null
    $runnerExit=$LASTEXITCODE
} finally {
    if ($null -eq $oldOverride) { Remove-Item Env:A04_COMPOSE_OVERRIDE -ErrorAction SilentlyContinue } else { $env:A04_COMPOSE_OVERRIDE=$oldOverride }
    if ($null -eq $oldSkip) { Remove-Item Env:A04_SKIP_BUILD -ErrorAction SilentlyContinue } else { $env:A04_SKIP_BUILD=$oldSkip }
    if ($null -eq $oldRuntime) { Remove-Item Env:A04_RUNTIME_ID -ErrorAction SilentlyContinue } else { $env:A04_RUNTIME_ID=$oldRuntime }
}
$junitPath=Join-Path $harness 'artifacts\junit.xml'
if (-not (Test-Path -LiteralPath $junitPath -PathType Leaf)) { throw "IDENTITY_PROFILE_JUNIT_REQUIRED:$runnerExit" }
[xml]$junit=Get-Content -LiteralPath $junitPath -Raw
$cases=@($junit.testsuites.testsuite.testcase)
$evidence=foreach($check in $checks){
    if ($check.id -eq 'E05') { [pscustomobject]@{ id=$check.id; name=$check.name; action="$($check.method) $($check.path)"; method=$check.method; path=$check.path; expectedStatus=$check.expectedStatus; actualStatus=$null; status='BLOCKED'; tableOrEntity=$check.tableOrEntity; expectedPersistence=$check.expectedPersistence; actualPersistence='NOT_VERIFIED'; events='NOT_VERIFIED'; ui='NOT_APPLICABLE'; sourceTests=$check.sourceTests }; continue }
    $matched=@($cases|Where-Object{$check.sourceTests -contains [string]$_.name});$failed=@($matched|Where-Object{$_.failure -or $_.error});$skipped=@($matched|Where-Object{$_.skipped})
    $status=if($matched.Count -gt 0 -and $failed.Count -eq 0 -and $skipped.Count -eq 0){'PASS'}elseif($failed.Count -gt 0){'FAIL'}else{'BLOCKED'}
    [pscustomobject]@{ id=$check.id; name=$check.name; action="$($check.method) $($check.path)"; method=$check.method; path=$check.path; expectedStatus=$check.expectedStatus; actualStatus=$status; status=$status; tableOrEntity=$check.tableOrEntity; expectedPersistence=$check.expectedPersistence; actualPersistence=if($status -eq 'PASS'){$check.expectedPersistence}else{'NOT_VERIFIED'}; events=if($status -eq 'PASS'){'REAL_HARNESS_EVIDENCE'}else{'NOT_VERIFIED'}; ui='NOT_APPLICABLE'; sourceTests=$check.sourceTests }
}
$overall=if(@($evidence|Where-Object status -eq 'FAIL').Count -gt 0){'FAIL'}elseif(@($evidence|Where-Object status -ne 'PASS').Count -gt 0){'BLOCKED'}else{'PASS'}
Write-Result $overall 'EXECUTED' "EXISTING_HARNESS_EXIT:$runnerExit" $evidence
