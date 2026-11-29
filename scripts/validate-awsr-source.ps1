[CmdletBinding()]
param([string]$RepositoryRoot = '')

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($RepositoryRoot)) {
    $RepositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
}

function Require-File([string]$relativePath) {
    $path = Join-Path $RepositoryRoot $relativePath
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing required source: $relativePath" }
    return Get-Content -LiteralPath $path -Raw
}

function Require-Pattern([string]$text, [string]$pattern, [string]$message) {
    $normalizedText = $text -replace "`r`n", "`n"
    if ($normalizedText -notmatch $pattern) { throw $message }
}

$root = Require-File 'infrastructure/kubernetes/awsr-demo/kustomization.yaml'
Require-Pattern $root 'resources:' 'AWSR root must have resources'
Require-Pattern $root '(?m)^  - apps$' 'AWSR root must compose application resources'
Require-Pattern $root '(?m)^  - stateful$' 'AWSR root must compose stateful resources'
Require-Pattern $root '(?m)^  - edge$' 'AWSR root must reuse the OPS2 edge resources'

$workloads = Require-File 'infrastructure/kubernetes/awsr-demo/apps/workloads.yaml'
foreach ($service in @('identity-service', 'profile-service', 'skill-service', 'marketplace-service')) {
    Require-Pattern $workloads "name: $service" "Missing workload/config for $service"
    Require-Pattern $workloads "image: ghcr.io/finalpbl/tutor-net/$service:IMAGE_NOT_BUILT" "$service must retain the image activation gate"
}
Require-Pattern $workloads '(?m)^  replicas: 0$' 'Application replicas must remain disabled until image and secret review'

$stateful = (Require-File 'infrastructure/kubernetes/awsr-demo/stateful/data-services.yaml') + (Require-File 'infrastructure/kubernetes/awsr-demo/stateful/messaging-and-objects.yaml')
foreach ($name in @('postgres', 'pgbouncer', 'redis', 'kafka', 'minio')) { Require-Pattern $stateful "name: $name" "Missing stateful component $name" }
Require-Pattern $stateful 'argocd\.argoproj\.io/sync-options: Prune=false' 'Stateful resources must be protected from prune'
Require-Pattern $stateful 'storageClassName: gp3' 'AWS stateful storage must use the EBS gp3 class'
Require-Pattern $stateful 'replicas: 0' 'Stateful workloads must remain gated before owner review'

$gitops = Require-File 'infrastructure/kubernetes/awsr-demo/gitops/observability-applications.yaml'
$gitopsNormalized = $gitops -replace "`r`n", "`n"
$applicationCount = ([regex]::Matches($gitopsNormalized, '(?m)^kind: Application$')).Count
if ($applicationCount -ne 6) { throw "Expected exactly six AWSR observability Applications, found $applicationCount" }
Require-Pattern $gitops 'targetRevision: 0f483fc75a2d383820bb3f36f5ded8711b0e0606' 'AWSR observability Applications must be pinned'
if ($gitops -match '(?m)^\s+automated:') { throw 'AWSR observability Applications must remain manual-sync' }

$terraform = Require-File 'infrastructure/terraform/awsr-demo/variables.tf'
Require-Pattern $terraform 'variable "enabled"' 'Terraform must have an explicit enabled gate'
Require-Pattern $terraform 'default\s+=\s+false' 'Terraform enabled gate must default false'
$terraformAll = $terraform + (Require-File 'infrastructure/terraform/awsr-demo/main.tf')
if ($terraformAll -match '(?i)terraform\s+(apply|destroy)') { throw 'Terraform source must not contain apply/destroy commands' }

$sourceFiles = Get-ChildItem -LiteralPath (Join-Path $RepositoryRoot 'infrastructure/kubernetes/awsr-demo') -File -Recurse
$sourceText = ($sourceFiles | ForEach-Object { Get-Content -LiteralPath $_.FullName -Raw }) -join "`n"
foreach ($forbidden in @('docker.sock', 'privileged: true', 'type: NodePort', 'type: LoadBalancer', ':latest')) {
    if ($sourceText -match [regex]::Escape($forbidden)) { throw "Forbidden migration source marker found: $forbidden" }
}

Write-Output 'AWSR_SOURCE_VALIDATION=PASS'
Write-Output 'Scope: static source only; no containers, clusters, AWS APIs, Terraform actions or full-stack tests executed.'
