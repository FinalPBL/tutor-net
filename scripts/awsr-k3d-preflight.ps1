[CmdletBinding()]
param(
    [string]$ClusterName = 'tn-awsr-20261120',
    [string]$ExpectedContext = 'k3d-tn-awsr-20261120'
)

$ErrorActionPreference = 'Stop'
Write-Output "AWSR preflight only; no cluster or container will be created."
Write-Output "Expected cluster: $ClusterName"
Write-Output "Expected kubectl context: $ExpectedContext"

foreach ($tool in @('docker', 'kubectl', 'k3d')) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Missing required tool: $tool"
    }
}

Write-Output 'The owner must run and retain sanitized evidence for:'
Write-Output '  docker context show; docker info; docker ps; k3d cluster list'
Write-Output '  available CPU/RAM/disk and port ownership'
Write-Output 'Then verify the daemon is migration-owned and not the R03 daemon.'
