[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Invoke-Wrapper {
    param([string]$Service, [string[]]$Arguments)
    Push-Location (Join-Path $repo "services/$Service")
    try {
        & .\mvnw.cmd @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw "Maven failed for $Service (exit $LASTEXITCODE)."
        }
    } finally {
        Pop-Location
    }
}

foreach ($service in @('feed-service', 'social-content-service', 'profile-service')) {
    Invoke-Wrapper $service @('-B', '-ntp', '-DskipTests', 'clean', 'package')
}

Invoke-Wrapper 'social-graph-service' @(
    '-B', '-ntp',
    '-Dit.test=SocialGraphFeedIT',
    '-Dfeed.jar=../feed-service/target/feed-service-0.1.0-SNAPSHOT.jar',
    '-Dsocial-content.jar=../social-content-service/target/social-content-service-0.1.0-SNAPSHOT.jar',
    '-Dprofile.jar=../profile-service/target/profile-service-0.1.0-SNAPSHOT.jar',
    'clean', 'verify'
)
