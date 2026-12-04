[CmdletBinding()]
param(
    [string]$ManifestFile = (Join-Path $PSScriptRoot 'service-preflight-manifest.json'),
    [ValidateSet('local','test','local-test')][string]$Profile = 'local-test'
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'LocalE2E.psm1') -Force

function Read-JsonFile([string]$Path) { Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json }
function Assert-LocalDbOverride([string]$Name, [string]$EnvName) {
    $value = [Environment]::GetEnvironmentVariable($EnvName)
    if ([string]::IsNullOrWhiteSpace($value)) { return $false }
    Assert-LocalDatabaseTarget $value
    return $true
}

if ($Profile -notin @('local','test','local-test')) { throw 'LOCAL_PROFILE_REQUIRED' }
foreach ($cloudName in @('AWS_PROFILE','AWS_DEFAULT_REGION','AWS_ACCESS_KEY_ID','GOOGLE_APPLICATION_CREDENTIALS')) {
    if (-not [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($cloudName))) { throw "CLOUD_CREDENTIAL_FORBIDDEN:$cloudName" }
}
$manifest = Read-JsonFile $ManifestFile
if ($manifest.schema -ne 'tutornet.local-e2e.service-preflight.v1') { throw 'PREFLIGHT_SCHEMA_REQUIRED' }
$plans = foreach ($service in @($manifest.services)) {
    $root = Join-Path (Join-Path $PSScriptRoot '..\..') ([string]$service.sourcePath)
    if (-not (Test-Path -LiteralPath $root -PathType Container)) { throw "SERVICE_SOURCE_REQUIRED:$($service.name)" }
    foreach ($relative in @($service.applicationFiles)) { if (-not (Test-Path -LiteralPath (Join-Path $root $relative) -PathType Leaf)) { throw "SERVICE_CONFIG_REQUIRED:$($service.name):$relative" } }
    if ([string]$service.composeState -eq 'source-defined-postgres-only' -and -not (Test-Path -LiteralPath (Join-Path $root $service.composePath) -PathType Leaf)) { throw "SERVICE_COMPOSE_REQUIRED:$($service.name)" }
    if ([string]$service.healthPath -ne '/actuator/health') { throw "SERVICE_HEALTH_PATH_UNEXPECTED:$($service.name)" }
    $dbReady = Assert-LocalDbOverride ([string]$service.name) ([string]$service.dbOverrideEnv)
    $missing = @($service.requiredEnv | Where-Object { [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($_)) })
    [pscustomobject]@{
        service=$service.name; state=if($dbReady -and $missing.Count -eq 0){'PREFLIGHT_READY'}else{'BLOCKED'}
        appPort=if([int]$service.hostPort -gt 0){$service.hostPort}else{8080}; healthPath=$service.healthPath
        sourceDefaultDatabase=$service.sourceDefaultDatabase; runtimeDbEnv=$service.runtimeDbEnv; dbOverrideEnv=$service.dbOverrideEnv; dbOverrideConfigured=$dbReady
        missingRequiredEnv=$missing; composeState=$service.composeState; started=$false; routesEnabled=$false
    }
}
$overall = if (@($plans | Where-Object state -eq 'BLOCKED').Count -eq 0) { 'PREFLIGHT_READY' } else { 'BLOCKED' }
[pscustomobject]@{ schema='tutornet.local-e2e.service-preflight-results.v1'; profile=$Profile; overall=$overall; services=@($plans); note='Preflight only; no process, container, database, build, route, or seed operation was performed.' } | ConvertTo-Json -Depth 20 -Compress
