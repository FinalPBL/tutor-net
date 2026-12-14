#Requires -Version 7.0
[CmdletBinding()]
param(
    [guid]$SubjectId,
    [guid]$GradeId,
    [guid[]]$ExpectedTutorOrder,
    [Parameter(Mandatory)][string]$StateFile,
    [uri]$GatewayUrl = 'http://127.0.0.1:48589',
    [uri]$MailpitUrl = 'http://127.0.0.1:41025',
    [ValidateNotNullOrEmpty()][ValidateLength(1, 255)][string]$Query = 'Algebra tutoring for Grade 10',
    [switch]$Execute,
    [switch]$ReuseSeed
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'LocalE2E.psm1') -Force
Assert-LocalRuntimeConfiguration -Profile 'local-test' -GatewayUrl $GatewayUrl -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e'
Assert-LocalEndpoint $MailpitUrl
if ($GatewayUrl.UserInfo -or $MailpitUrl.UserInfo) { throw 'LOCAL_USERINFO_FORBIDDEN' }
if ([string]::IsNullOrWhiteSpace($Query)) { throw 'AI_FIXTURE_QUERY_REQUIRED' }
if ($SubjectId -eq [guid]::Empty -or $GradeId -eq [guid]::Empty -or -not $SubjectId -or -not $GradeId) {
    throw 'AI_FIXTURE_TAXONOMY_REQUIRED'
}
$expected = @($ExpectedTutorOrder | ForEach-Object { $_.ToString() })
if ($expected.Count -lt 2 -or $expected.Count -gt 16 -or $ExpectedTutorOrder -contains [guid]::Empty -or
    @($expected | Sort-Object -Unique).Count -ne $expected.Count) {
    throw 'AI_FIXTURE_INVALID_TUTOR_IDS'
}
$expectedKey = $expected -join ','
$expectedSet = ($expected | Sort-Object) -join ','
if ($expectedKey -ceq $expectedSet) { throw 'AI_FIXTURE_EXPECTED_ORDER_EQUALS_BASELINE' }
if (-not $Execute) {
    [pscustomobject]@{status='DRY_RUN'; authenticatedJourney='NOT_RUN'; candidateCount=$expected.Count} |
        ConvertTo-Json -Compress
    return
}

function Invoke-JourneyApi {
    param([string]$Step, [string]$Method, [uri]$Uri, [int]$Status, [string]$Token, [object]$Body)
    $request = New-LocalApiRequest -Method $Method -Uri $Uri.AbsoluteUri -Token $Token -Body $Body
    try {
        $response = Invoke-WebRequest @request -NoProxy -MaximumRedirection 0 -TimeoutSec 12 -SkipHttpErrorCheck
    } catch {
        throw "AI_JOURNEY_UNREACHABLE:${Step}"
    }
    if ([int]$response.StatusCode -ne $Status) {
        throw "AI_JOURNEY_STATUS:${Step}:$([int]$response.StatusCode):EXPECTED:$Status"
    }
    if ($Status -ne 401 -and $response.Content) {
        try { return $response.Content | ConvertFrom-Json }
        catch { throw "AI_JOURNEY_INVALID_JSON:${Step}" }
    }
}

$null = Invoke-JourneyApi 'gateway-health' GET ([uri]::new($GatewayUrl, '/actuator/health')) 200
$jwks = Invoke-JourneyApi 'identity-jwks' GET ([uri]::new($GatewayUrl, '/.well-known/jwks.json')) 200
if (-not $jwks -or -not $jwks.PSObject.Properties['keys'] -or -not $jwks.keys) {
    throw 'AI_JOURNEY_IDENTITY_JWKS_EMPTY'
}
$null = Invoke-JourneyApi 'mailpit' GET ([uri]::new($MailpitUrl, '/api/v1/messages')) 200
$path = '/api/v1/ai/matching/recommendations'
$null = Invoke-JourneyApi 'matching-without-bearer' POST ([uri]::new($GatewayUrl, $path)) 401 -Body @{
    opportunityId = [guid]::Empty; limit = $expected.Count
}

$seedFile = Join-Path $PSScriptRoot 'ai-matching-fixture.json'
if (-not $ReuseSeed) {
    $seedArgs = @{GatewayUrl=$GatewayUrl; MailpitUrl=$MailpitUrl; SeedFile=$seedFile
        StateFile=$StateFile; Profile='local-test'; Execute=$true}
    & (Join-Path $PSScriptRoot 'seed-local-e2e.ps1') @seedArgs | Out-Null
}
$seed = Get-Content -LiteralPath $seedFile -Raw | ConvertFrom-Json
$state = Get-Content -LiteralPath $StateFile -Raw | ConvertFrom-Json
$account = @($state.accounts | Where-Object { $_.key -eq 'learner' -and $_.fixtureOwner -eq 'local-e2e' })
if ($state.schema -cne 'tutornet.local-e2e.state.v1' -or $state.owner -cne 'local-e2e' -or
    $state.fixtureId -cne $seed.fixtureId -or $account.Count -ne 1 -or $account[0].email -cne $seed.accounts[0].email) {
    throw 'AI_FIXTURE_LEARNER_OWNERSHIP_REQUIRED'
}
$identity = Invoke-JourneyApi 'identity-login' POST ([uri]::new($GatewayUrl, '/api/v1/auth/login')) 200 -Body @{
    email = $seed.accounts[0].email
    password = [Environment]::GetEnvironmentVariable('TUTORNET_LOCAL_LEARNER_PASSWORD')
}
$token = [string]$identity.accessToken
if (-not $token) { throw 'AI_JOURNEY_IDENTITY_TOKEN_MISSING' }

$searchPath = "/api/v1/search/tutors?subjectId=$SubjectId&gradeId=$GradeId&mode=ONLINE&size=100&sort=id"
$page = Invoke-JourneyApi 'fixture-search' GET ([uri]::new($GatewayUrl, $searchPath)) 200 $token
$searchIds = @($page.items | ForEach-Object { [string]$_.id } | Sort-Object) -join ','
if ($page.hasNext -isnot [bool] -or $page.hasNext -or $searchIds -cne $expectedSet) { throw 'AI_FIXTURE_SEARCH_PAGE_MISMATCH' }
foreach ($tutor in $page.items) {
    if (-not ([string]$tutor.profile.fullName).StartsWith('Local AI Fixture ', [StringComparison]::Ordinal) -or
        [string]::IsNullOrWhiteSpace([string]$tutor.profile.bio)) {
        throw 'AI_FIXTURE_SYNTHETIC_PUBLIC_PROJECTION_REQUIRED'
    }
}

$opportunity = Invoke-JourneyApi 'fixture-create-opportunity' POST ([uri]::new($GatewayUrl, '/api/v1/opportunities')) 201 $token @{
    subjectId=$SubjectId; gradeId=$GradeId; title=$Query; teachingMode='ONLINE'
    description='Synthetic local V14.1 AI matching acceptance fixture'
}
$id = [guid]::Empty
if (-not [guid]::TryParseExact([string]$opportunity.id, 'D', [ref]$id) -or $id -eq [guid]::Empty) {
    throw 'AI_FIXTURE_CREATED_OPPORTUNITY_ID_INVALID'
}
try {
    $detail = Invoke-JourneyApi 'fixture-owner-readback' GET ([uri]::new($GatewayUrl, "/api/v1/opportunities/$id")) 200 $token
    if ($detail.id -cne $id.ToString() -or $detail.learnerUserId -cne $account[0].userId -or
        $detail.status -cne 'OPEN' -or $detail.title -cne $Query -or
        $detail.subjectId -cne $SubjectId.ToString() -or $detail.gradeId -cne $GradeId.ToString() -or
        $detail.teachingMode -cne 'ONLINE') {
        throw 'AI_FIXTURE_OPPORTUNITY_MISMATCH'
    }
    $result = Invoke-JourneyApi 'authenticated-matching' POST ([uri]::new($GatewayUrl, $path)) 200 $token @{
        opportunityId=$id; limit=$expected.Count
    }
    $actual = @($result.items | ForEach-Object { [string]$_.tutorId }) -join ','
    if ($result.contractVersion -cne 'ai-matching-v1' -or
        $result.sourceRevisions.e5Revision -cne 'fd1525a9fd15316a2d503bf26ab031a61d056e98' -or
        $actual -cne $expectedKey) { throw 'AI_JOURNEY_MODEL_ORDER_NOT_VERIFIED' }
    for ($index = 0; $index -lt $expected.Count; $index++) {
        $item = $result.items[$index]
        if ($item.decision -cne 'ELIGIBLE' -or $item.rankKey -cnotcontains ('e5-position-{0:D2}' -f $index)) {
            throw 'AI_JOURNEY_MODEL_POSITION_NOT_VERIFIED'
        }
    }
} finally {
    try {
        $cancelled = Invoke-JourneyApi 'fixture-cancel-opportunity' POST ([uri]::new($GatewayUrl, "/api/v1/opportunities/$id/cancel")) 200 $token
        if ($cancelled.id -cne $id.ToString() -or $cancelled.status -cne 'CANCELLED') {
            throw 'AI_FIXTURE_CANCELLATION_NOT_VERIFIED'
        }
    } catch {
        Write-Warning "Cancellation unverified for synthetic opportunity $id."
        throw
    }
}
[pscustomobject]@{
    status='PASS'; authenticatedJourney='PASS'; candidateCount=$expected.Count
    modelRevision=$result.sourceRevisions.e5Revision; fixtureOpportunity='CANCELLED'
} | ConvertTo-Json -Compress
