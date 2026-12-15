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

function New-LocalApiRequest {
    param([Parameter(Mandatory)][string]$Method, [Parameter(Mandatory)][string]$Uri, [string]$Token, [object]$Body, [string]$ContentType = 'application/json')
    $headers = @{}
    if (-not [string]::IsNullOrWhiteSpace($Token)) { $headers.Authorization = "Bearer $Token" }
    $request = @{ Method = $Method; Uri = $Uri; Headers = $headers; UseBasicParsing = $true }
    if ($null -ne $Body) { $request.ContentType = $ContentType; $request.Body = $Body | ConvertTo-Json -Depth 40 -Compress }
    return $request
}

function Assert-LocalSeedStepOrder {
    param([Parameter(Mandatory)][string[]]$Steps)
    $expected = @('register', 'verification-request', 'verification-confirm', 'login')
    $last = -1
    foreach ($step in $Steps) {
        $index = [array]::IndexOf($expected, $step)
        if ($index -lt 0 -or $index -lt $last) { throw 'SEED_AUTH_SEQUENCE_REQUIRED: register, local Mailpit verification, then login.' }
        $last = $index
    }
    if ($Steps -contains 'register' -and $Steps -contains 'login' -and -not ($Steps -contains 'verification-confirm')) { throw 'SEED_AUTH_VERIFICATION_REQUIRED: login cannot precede local Mailpit confirmation.' }
    return $true
}

function Assert-LocalMatchingProjection {
    param(
        [Parameter(Mandatory)][object]$Page,
        [Parameter(Mandatory)][string[]]$TutorOrder,
        [Parameter(Mandatory)][object[]]$Profiles
    )
    if (-not $Page.PSObject.Properties['total'] -or -not $Page.PSObject.Properties['nextCursor'] -or
        -not $Page.PSObject.Properties['items'] -or
        ($Page.total -isnot [int] -and $Page.total -isnot [long]) -or $Page.total -ne $TutorOrder.Count -or
        $null -ne $Page.nextCursor -or $Page.items -isnot [array] -or $Page.items.Count -ne $TutorOrder.Count -or
        $Profiles.Count -ne $TutorOrder.Count) { throw 'AI_FIXTURE_SEARCH_SNAPSHOT_MISMATCH' }
    for ($index = 0; $index -lt $TutorOrder.Count; $index++) {
        $matches = @($Page.items | Where-Object { $_.id -ceq $TutorOrder[$index] })
        if ($matches.Count -ne 1) { throw 'AI_FIXTURE_SEARCH_SNAPSHOT_MISMATCH' }
        $profile = $matches[0].profile
        if ($profile.fullName -cne $Profiles[$index].fullName -or $profile.bio -cne $Profiles[$index].bio) {
            throw 'AI_FIXTURE_SYNTHETIC_PUBLIC_PROJECTION_REQUIRED'
        }
    }
}

Export-ModuleMember -Function Test-LocalEndpoint, Assert-LocalEndpoint, Assert-LocalDatabaseTarget, Assert-LocalRuntimeConfiguration, Assert-LocalSeedDocument, New-LocalApiRequest, Assert-LocalSeedStepOrder, Assert-LocalMatchingProjection
