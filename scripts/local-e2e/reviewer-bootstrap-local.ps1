[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })][string]$ProtectedInput,
    [uri]$IdentityUrl = ([uri]'http://127.0.0.1:48080'),
    [string]$DatabaseTarget = 'jdbc:postgresql://127.0.0.1:46432/identity_e2e',
    [string]$DatabaseSchema = 'public',
    [string]$DatabaseOwner = 'identity_e2e',
    [ValidateSet('local','test','local-test')][string]$Profile = 'local',
    [switch]$Live,
    [switch]$OwnerApproved
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'LocalE2E.psm1') -Force

Assert-LocalEndpoint $IdentityUrl
Assert-LocalRuntimeConfiguration -Profile $Profile -GatewayUrl $IdentityUrl -DatabaseTarget $DatabaseTarget
$resolved = (Resolve-Path -LiteralPath $ProtectedInput).Path
if ($resolved.StartsWith((Resolve-Path -LiteralPath $PSScriptRoot).Path, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'REVIEWER_PROTECTED_INPUT_REQUIRED: reviewer input must be outside the repository.'
}
$fixture = Get-Content -LiteralPath $resolved -Raw | ConvertFrom-Json
$plan = New-LocalReviewerBootstrapPlan -Fixture $fixture -DatabaseTarget $DatabaseTarget -DatabaseSchema $DatabaseSchema -DatabaseOwner $DatabaseOwner -Profile $Profile -Live:$Live -OwnerApproved:$OwnerApproved
$plan | ConvertTo-Json -Depth 20 -Compress
