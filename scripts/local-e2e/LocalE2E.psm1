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

function Assert-LocalReviewerFixture {
    param([Parameter(Mandatory)][object]$Fixture)
    if ([string]$Fixture.schema -ne 'tutornet.local-e2e.reviewer-fixture.v1') { throw 'REVIEWER_SCHEMA_REQUIRED' }
    if ([string]$Fixture.fixtureId -notmatch '^[A-Za-z0-9._-]+$') { throw 'REVIEWER_FIXTURE_ID_REQUIRED' }
    $parsed = [guid]::Empty
    if (-not [guid]::TryParse([string]$Fixture.reviewerUserId, [ref]$parsed)) { throw 'REVIEWER_USER_UUID_REQUIRED' }
    if ([string]$Fixture.reviewerEmail -notmatch '(?i)^[^@\s]+@example\.test$') { throw 'REVIEWER_EMAIL_DOMAIN_REQUIRED' }
    if ([string]$Fixture.createdBy -ne 'identity-api' -or [string]$Fixture.verifiedBy -ne 'identity-api') {
        throw 'REVIEWER_API_PROVENANCE_REQUIRED: creation and verification must be performed by Identity APIs.'
    }
    $json = $Fixture | ConvertTo-Json -Depth 20 -Compress
    if ($json -match '(?i)"(password|accessToken|refreshToken|verificationToken|sessionToken|secret|privateKey|credential)"\s*:') {
        throw 'REVIEWER_CREDENTIAL_FIELD_FORBIDDEN: protected fixture stores IDs/provenance only.'
    }
    foreach ($role in @($Fixture.roleSnapshot)) {
        if ([string]::IsNullOrWhiteSpace([string]$role.role)) { throw 'REVIEWER_ROLE_SNAPSHOT_REQUIRED' }
        if ([string]$role.source -ne 'identity-api') { throw 'REVIEWER_ROLE_SNAPSHOT_SOURCE_REQUIRED' }
    }
    return $true
}

function Assert-LocalReviewerDatabaseBinding {
    param(
        [Parameter(Mandatory)][string]$DatabaseTarget,
        [string]$DatabaseSchema = 'public',
        [string]$DatabaseOwner = 'identity_e2e'
    )
    Assert-LocalDatabaseTarget $DatabaseTarget
    $uri = [uri]($DatabaseTarget -replace '^jdbc:', '')
    if ($uri.AbsolutePath.Trim('/') -ne 'identity_e2e') { throw 'REVIEWER_DATABASE_REQUIRED: identity_e2e database required.' }
    if ($DatabaseSchema -ne 'public') { throw 'REVIEWER_SCHEMA_OWNER_REQUIRED: public schema required.' }
    if ($DatabaseOwner -ne 'identity_e2e') { throw 'REVIEWER_SCHEMA_OWNER_REQUIRED: identity_e2e owner required.' }
    return $true
}

function New-LocalReviewerBootstrapPlan {
    param(
        [Parameter(Mandatory)][object]$Fixture,
        [Parameter(Mandatory)][string]$DatabaseTarget,
        [string]$DatabaseSchema = 'public',
        [string]$DatabaseOwner = 'identity_e2e',
        [ValidateSet('local','test','local-test')][string]$Profile = 'local',
        [switch]$Live,
        [switch]$OwnerApproved
    )
    Assert-LocalReviewerFixture $Fixture
    Assert-LocalReviewerDatabaseBinding -DatabaseTarget $DatabaseTarget -DatabaseSchema $DatabaseSchema -DatabaseOwner $DatabaseOwner
    if ($Live -and -not $OwnerApproved) { throw 'REVIEWER_LIVE_DISABLED_UNTIL_OWNER_APPROVAL: grant execution is disabled.' }
    if ($Live) { throw 'REVIEWER_GRANT_API_CONTRACT_REQUIRED: no grant endpoint is enabled by assumption.' }
    [pscustomobject]@{
        schema = 'tutornet.local-e2e.reviewer-bootstrap-plan.v1'
        status = 'DRY_RUN'
        liveEnabled = $false
        profile = $Profile
        databaseTarget = $DatabaseTarget
        databaseSchema = $DatabaseSchema
        databaseOwner = $DatabaseOwner
        fixtureId = [string]$Fixture.fixtureId
        reviewerUserId = [string]$Fixture.reviewerUserId
        existingRoleSnapshot = @($Fixture.roleSnapshot | ForEach-Object { [pscustomobject]@{ role=[string]$_.role; source=[string]$_.source } })
        requiredProof = @(
            [pscustomobject]@{ check='identity-reviewer-login'; status='NOT_RUN' },
            [pscustomobject]@{ check='profile-approval'; status='NOT_RUN' },
            [pscustomobject]@{ check='identity-kafka-role-projection'; status='NOT_RUN' }
        )
        proposedGrants = @([pscustomobject]@{
            role = 'ADMIN'
            status = 'PROPOSED'
            execute = $false
            reason = 'single missing ADMIN grant; owner approval and exact supported API are required'
        })
        cleanup = 'DISABLED'
    }
}

Export-ModuleMember -Function Test-LocalEndpoint, Assert-LocalEndpoint, Assert-LocalDatabaseTarget, Assert-LocalRuntimeConfiguration, Assert-LocalSeedDocument, New-LocalApiRequest, Assert-LocalSeedStepOrder, Assert-LocalReviewerFixture, Assert-LocalReviewerDatabaseBinding, New-LocalReviewerBootstrapPlan
