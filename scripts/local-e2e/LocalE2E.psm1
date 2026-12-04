Set-StrictMode -Version Latest

function Test-LocalEndpoint {
    param([Parameter(Mandatory)][uri]$Uri)
    return $Uri.Scheme -eq 'http' -and @('localhost', '127.0.0.1', '::1') -contains $Uri.Host
}

function Assert-LocalEndpoint {
    param([Parameter(Mandatory)][uri]$Uri)
    if (-not (Test-LocalEndpoint $Uri)) { throw 'LOCAL_TARGET_REQUIRED: HTTP loopback endpoint required.' }
    if ($Uri.AbsolutePath -ne '/' -or $Uri.Query -or $Uri.Fragment) { throw 'LOCAL_ORIGIN_REQUIRED: endpoint must not contain a path, query, or fragment.' }
}

function Assert-LocalDatabaseTarget {
    param([Parameter(Mandatory)][string]$Target)
    try { $uri = [uri]($Target -replace '^jdbc:', '') } catch { throw 'LOCAL_DATABASE_REQUIRED: invalid JDBC URL.' }
    if ($uri.Scheme -ne 'postgresql' -or @('localhost', '127.0.0.1', '::1') -notcontains $uri.Host) {
        throw 'LOCAL_DATABASE_REQUIRED: PostgreSQL loopback target required.'
    }
}

function Assert-LocalRuntimeConfiguration {
    param(
        [Parameter(Mandatory)][string]$Profile,
        [Parameter(Mandatory)][uri]$GatewayUrl,
        [Parameter(Mandatory)][string]$DatabaseTarget
    )
    if ($Profile -notin @('local', 'test', 'local-test')) { throw 'LOCAL_PROFILE_REQUIRED: production/cloud profiles are forbidden.' }
    Assert-LocalEndpoint $GatewayUrl
    Assert-LocalDatabaseTarget $DatabaseTarget
    foreach ($name in @('AWS_PROFILE', 'AWS_DEFAULT_REGION', 'AWS_ACCESS_KEY_ID', 'GOOGLE_APPLICATION_CREDENTIALS')) {
        if (-not [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
            throw "CLOUD_CREDENTIAL_FORBIDDEN:$name"
        }
    }
}

function Assert-LocalSeedDocument {
    param([Parameter(Mandatory)][object]$Seed)
    if ([string]$Seed.schema -ne 'tutornet.local-e2e.seed.v1') { throw 'SEED_SCHEMA_REQUIRED' }
    if ([string]::IsNullOrWhiteSpace([string]$Seed.fixtureId)) { throw 'SEED_FIXTURE_ID_REQUIRED' }
    $json = $Seed | ConvertTo-Json -Depth 40 -Compress
    if ($json -match '(?i)"(password|accessToken|refreshToken|verificationToken|sessionToken|secret|privateKey|credential)"\s*:') {
        throw 'SEED_CREDENTIAL_FIELD_FORBIDDEN: credentials are environment-only.'
    }
    foreach ($account in @($Seed.accounts)) {
        if ([string]::IsNullOrWhiteSpace([string]$account.key)) { throw 'SEED_ACCOUNT_KEY_REQUIRED' }
        if ([string]$account.email -notmatch '(?i)^[^@\s]+@example\.test$') { throw 'SEED_EMAIL_DOMAIN_REQUIRED' }
    }
    return $true
}

Export-ModuleMember -Function Test-LocalEndpoint, Assert-LocalEndpoint, Assert-LocalDatabaseTarget, Assert-LocalRuntimeConfiguration, Assert-LocalSeedDocument
