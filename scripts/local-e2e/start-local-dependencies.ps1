[CmdletBinding(SupportsShouldProcess)]
param(
    [string]$ProjectName = 'tutornet-identity-become-tutor',
    [string]$ComposeFile = (Join-Path $PSScriptRoot '..\..\integration-tests\identity-profile-e2e\compose.yaml'),
    [string]$ComposeOverride = (Join-Path $PSScriptRoot '..\..\integration-tests\become-tutor-e2e\compose.override.yaml'),
    [int]$WaitTimeout = 150
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
foreach ($path in @($ComposeFile, $ComposeOverride)) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "COMPOSE_FILE_REQUIRED:$path" }
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'DOCKER_CLI_REQUIRED' }
$compose = @('-p', $ProjectName, '-f', (Resolve-Path $ComposeFile).Path, '-f', (Resolve-Path $ComposeOverride).Path)
& docker compose @compose config --quiet
if ($LASTEXITCODE -ne 0) { throw 'COMPOSE_CONFIG_INVALID' }
if ($PSCmdlet.ShouldProcess($ProjectName, 'start existing local dependency compose project and wait for health')) {
    & docker compose @compose up -d --wait --wait-timeout $WaitTimeout
    if ($LASTEXITCODE -ne 0) { throw 'LOCAL_DEPENDENCY_START_FAILED' }
    [pscustomobject]@{ status='STARTED'; project=$ProjectName; composeFiles=@((Resolve-Path $ComposeFile).Path, (Resolve-Path $ComposeOverride).Path); waitTimeout=$WaitTimeout } | ConvertTo-Json -Compress
} else {
    [pscustomobject]@{ status='WHATIF'; project=$ProjectName; composeFiles=@((Resolve-Path $ComposeFile).Path, (Resolve-Path $ComposeOverride).Path); waitTimeout=$WaitTimeout } | ConvertTo-Json -Compress
}
