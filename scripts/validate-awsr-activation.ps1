[CmdletBinding()]
param(
    [string]$OverlayPath,
    [switch]$MarketplaceSkillGrpcOnly
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($OverlayPath)) {
    $OverlayPath = Join-Path $PSScriptRoot '..\infrastructure\kubernetes\awsr-demo\activation'
}
$resolvedOverlay = (Resolve-Path $OverlayPath).Path
$basePath = Join-Path (Split-Path $resolvedOverlay -Parent) 'apps'
$baseRendered = & kubectl kustomize $basePath --load-restrictor LoadRestrictionsNone 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Base workload render failed: $baseRendered"
}
$baseDocuments = ($baseRendered -join "`n") -split '(?m)^---\s*$'
$rendered = & kubectl kustomize $resolvedOverlay --load-restrictor LoadRestrictionsNone 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Kustomize render failed: $rendered"
}

$text = $rendered -join "`n"
$documents = $text -split '(?m)^---\s*$'
$baseMarketplaceConfig = ($baseDocuments | Where-Object { $_ -match '(?m)\bname:\s*marketplace-service-config\b' }) -join "`n"
if ($baseMarketplaceConfig -notmatch '(?m)^\s*SKILL_GRPC_ENABLED:\s*"?false') {
    throw 'Marketplace Skill gRPC must remain disabled in the base workloads.'
}
$marketplaceConfig = ($documents | Where-Object { $_ -match '(?m)\bname:\s*marketplace-service-config\b' }) -join "`n"
if ($marketplaceConfig -notmatch '(?m)^\s*SKILL_GRPC_ENABLED:\s*"?true') {
    throw 'Marketplace Skill gRPC mTLS is not enabled in the activation overlay.'
}
foreach ($entry in @{
        SKILL_GRPC_CERTIFICATE_CHAIN = '/etc/tutornet/skill-grpc/client.crt'
        SKILL_GRPC_PRIVATE_KEY = '/etc/tutornet/skill-grpc/client.key'
        SKILL_GRPC_TRUST_CERTIFICATE_COLLECTION = '/etc/tutornet/skill-grpc/ca.crt'
    }.GetEnumerator()) {
    if ($marketplaceConfig -notmatch "(?m)^\s*$([regex]::Escape($entry.Key)):\s*$([regex]::Escape($entry.Value))\s*$") {
        throw "Enabled Marketplace Skill gRPC is missing the expected activation setting: $($entry.Key)"
    }
}
$marketplaceDeployment = ($documents | Where-Object {
        $_ -match '(?m)^kind:\s*Deployment\s*$' -and $_ -match '(?m)^\s{2}name:\s*marketplace-service\s*$'
    }) -join "`n"
if ($marketplaceDeployment -notmatch '(?ms)-\s+mountPath:\s*/etc/tutornet/skill-grpc\s+name:\s*skill-grpc-client-tls\s+readOnly:\s*true') {
    throw 'Enabled Marketplace Skill gRPC is missing its read-only TLS Secret volume mount.'
}
if ($marketplaceDeployment -notmatch '(?ms)volumes:\s*-\s*name:\s*skill-grpc-client-tls\s+secret:\s*optional:\s*false\s+secretName:\s*marketplace-skill-grpc-client-tls') {
    throw 'Enabled Marketplace Skill gRPC is missing its required TLS Secret volume.'
}
if ($MarketplaceSkillGrpcOnly) {
    Write-Output 'Marketplace Skill gRPC activation renders with its required TLS configuration and mount.'
    return
}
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
        'api-gateway-runtime',
        'identity-service-runtime',
        'profile-service-runtime',
        'skill-service-runtime',
        'marketplace-service-runtime',
        'social-content-service-runtime',
        'kafka-runtime',
        'kafka-provisioning',
        'marketplace-skill-grpc-client-tls',
        'skill-grpc-tls',
        'api-gateway-tls')) {
    $escapedRequired = [regex]::Escape($required)
    if ($text -notmatch "(?m)\b(?:name|secretName):\s*$escapedRequired\b") {
        throw "Required owner-created secret reference is missing: $required"
    }
}

$skillConfig = ($documents | Where-Object { $_ -match '(?m)\bname:\s*skill-service-config\b' }) -join "`n"
if ($skillConfig -notmatch '(?m)^\s*GRPC_SERVER_ENABLED:\s*"?true') {
    throw 'Skill gRPC TLS server is not enabled in the activation overlay.'
}
$kafkaAclJob = ($documents | Where-Object { $_ -match '(?m)\bname:\s*kafka-acl-provisioner\b' }) -join "`n"
if ($kafkaAclJob -notmatch '(?m)^\s*suspend:\s*false') {
    throw 'Kafka ACL/topic provisioning Job is not enabled in the activation overlay.'
}

Write-Output "AWSR activation render is structurally safe; owner inputs and live AWS checks remain required."
