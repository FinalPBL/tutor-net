[CmdletBinding()]
param(
    [string]$OverlayPath = (Join-Path $PSScriptRoot '..\infrastructure\kubernetes\awsr-demo\activation')
)

$ErrorActionPreference = 'Stop'
$resolvedOverlay = (Resolve-Path $OverlayPath).Path
$rendered = & kubectl kustomize $resolvedOverlay --load-restrictor LoadRestrictionsNone 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Kustomize render failed: $rendered"
}

$text = $rendered -join "`n"
$documents = $text -split '(?m)^---\s*$'
$activeNames = @('identity-service', 'profile-service', 'skill-service', 'marketplace-service', 'social-content-service', 'feed-service', 'notification-service', 'review-service', 'api-gateway', 'postgres', 'pgbouncer', 'redis', 'kafka', 'kafka-acl-provisioner')
$activeDocuments = foreach ($name in $activeNames) {
    $escaped = [regex]::Escape($name)
    $documents | Where-Object {
        $_ -match "(?m)^\s{2}name:\s*$escaped\s*$" -and
        $_ -match '(?m)^kind:\s*(Deployment|StatefulSet|Job)\s*$' -and
        ($_ -match '(?m)^\s{2}replicas:\s*1\s*$' -or $_ -match '(?m)^\s{2}suspend:\s*false\s*$')
    }
}
if (-not $activeDocuments) {
    throw 'No activated workload documents were rendered.'
}

$forbidden = @('REPLACE_WITH_', 'IMAGE_NOT_BUILT', 'PHASE2_INPUT_REQUIRED', 'DENY_ALL', 'REPLACE_WITH_OWNER_APPROVED')
foreach ($document in $activeDocuments) {
    foreach ($marker in $forbidden) {
        if ($document.Contains($marker)) {
            throw "Activated workload still contains forbidden placeholder: $marker"
        }
    }
}

$activeConfigNames = @('identity-service-config', 'profile-service-config', 'skill-service-config', 'marketplace-service-config', 'social-content-service-config', 'feed-service-config', 'notification-service-config', 'review-service-config')
$activeConfigDocuments = foreach ($name in $activeConfigNames) {
    $escaped = [regex]::Escape($name)
    $documents | Where-Object { $_ -match "(?m)^\s{2}name:\s*$escaped\s*$" -and $_ -match '(?m)^kind:\s*ConfigMap\s*$' }
}
foreach ($document in $activeConfigDocuments) {
    foreach ($marker in $forbidden) {
        if ($document.Contains($marker)) {
            throw "Activated configuration still contains forbidden placeholder: $marker"
        }
    }
}

$images = $activeDocuments | ForEach-Object { [regex]::Matches($_, '(?m)^\s*image:\s*([^\s]+)') | ForEach-Object { $_.Groups[1].Value } }
$invalidImages = $images | Where-Object { $_ -notmatch '@sha256:[0-9a-f]{64}$' }
if ($invalidImages) {
    throw "Every activated image must be pinned by a sha256 digest: $($invalidImages -join ', ')"
}

foreach ($required in @(
        'name: api-gateway-runtime',
        'name: identity-service-runtime',
        'name: profile-service-runtime',
        'name: skill-service-runtime',
        'name: marketplace-service-runtime',
        'name: social-content-service-runtime',
        'name: kafka-runtime',
        'name: kafka-provisioning',
        'name: marketplace-skill-grpc-client-tls',
        'name: skill-grpc-tls',
        'name: api-gateway-tls')) {
    if (-not $text.Contains($required)) {
        throw "Required owner-created secret reference is missing: $required"
    }
}

if ($text -notmatch '(?ms)name: marketplace-service-config.*?SKILL_GRPC_ENABLED:\s*"?true') {
    throw 'Marketplace Skill gRPC mTLS is not enabled in the activation overlay.'
}
if ($text -notmatch '(?ms)name: skill-service-config.*?GRPC_SERVER_ENABLED:\s*"?true') {
    throw 'Skill gRPC TLS server is not enabled in the activation overlay.'
}
if ($text -notmatch '(?ms)name: kafka-acl-provisioner.*?suspend:\s*false') {
    throw 'Kafka ACL/topic provisioning Job is not enabled in the activation overlay.'
}

Write-Output "AWSR activation render is structurally safe; owner inputs and live AWS checks remain required."
