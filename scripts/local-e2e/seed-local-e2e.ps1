[CmdletBinding()]
param(
    [Parameter(Mandatory)][uri]$GatewayUrl,
    [Parameter(Mandatory)][ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })][string]$SeedFile,
    [string]$StateFile = (Join-Path $PSScriptRoot '.state\seed-state.json'),
    [uri]$MailpitUrl = ([uri]'http://127.0.0.1:48025'),
    [ValidateSet('local','test','local-test')][string]$Profile = 'local',
    [switch]$Execute,
    [switch]$Cleanup
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'LocalE2E.psm1') -Force

function Read-JsonFile([string]$Path) { Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json }
function Get-Slug([object]$Account) { ([string]$Account.key).ToUpperInvariant() -replace '[^A-Z0-9]', '_' }
function Join-LocalPath([string]$Path) { [uri]::new($GatewayUrl, $Path.TrimStart('/')).AbsoluteUri }
function Save-State([object]$State) {
    $parent = Split-Path -Parent $StateFile; New-Item -ItemType Directory -Path $parent -Force | Out-Null
    $State | ConvertTo-Json -Depth 40 | Set-Content -LiteralPath $StateFile -Encoding utf8
}
function Read-State {
    if (-not (Test-Path -LiteralPath $StateFile -PathType Leaf)) { return [pscustomobject]@{ schema='tutornet.local-e2e.state.v1'; owner='local-e2e'; fixtureId=''; accounts=@(); resources=@() } }
    $state = Read-JsonFile $StateFile
    if (-not $state.PSObject.Properties['schema'] -or -not $state.PSObject.Properties['owner'] -or -not $state.PSObject.Properties['fixtureId'] -or -not $state.PSObject.Properties['accounts'] -or $state.schema -ne 'tutornet.local-e2e.state.v1' -or $state.owner -ne 'local-e2e' -or $state.accounts -isnot [array]) { throw 'STATE_OWNER_OR_SCHEMA_INVALID' }
    return $state
}
function Invoke-LocalApi {
    param([string]$Method, [string]$Path, [string]$Token, [object]$Body = $null, [string]$ContentType = 'application/json')
    $request = New-LocalApiRequest -Method $Method -Uri (Join-LocalPath $Path) -Token $Token -Body $Body -ContentType $ContentType
    $request.MaximumRedirection = 0
    $request.TimeoutSec = 12
    if ($PSVersionTable.PSVersion.Major -ge 7) { $request.NoProxy = $true }
    try {
        $response = Invoke-WebRequest @request
        $parsed = $null; if ($response.Content) { try { $parsed=$response.Content | ConvertFrom-Json } catch {} }
        return [pscustomobject]@{ Status=[int]$response.StatusCode; Body=$parsed }
    } catch {
        if ($_.Exception.PSObject.Properties.Name -contains 'Response' -and $null -ne $_.Exception.Response) { return [pscustomobject]@{ Status=[int]$_.Exception.Response.StatusCode.value__; Body=$null } }
        throw
    }
}

function Get-MailpitVerificationToken([string]$Email) {
    $request = @{ UseBasicParsing=$true; TimeoutSec=10; MaximumRedirection=0 }
    if ($PSVersionTable.PSVersion.Major -ge 7) { $request.NoProxy = $true }
    $messages = (Invoke-WebRequest @request -Uri ([uri]::new($MailpitUrl, '/api/v1/messages').AbsoluteUri)).Content | ConvertFrom-Json
    foreach ($message in @($messages.messages)) {
        if ($message.To -and ($message.To | ConvertTo-Json -Compress) -notmatch [regex]::Escape($Email)) { continue }
        $detail = (Invoke-WebRequest @request -Uri ([uri]::new($MailpitUrl, "/api/v1/message/$($message.ID)").AbsoluteUri)).Content
        $match = [regex]::Match($detail, '[#?&]token=([A-Za-z0-9_-]+)')
        if ($match.Success) { return $match.Groups[1].Value }
    }
    return $null
}

function Wait-MailpitVerificationToken([string]$Email, [int]$TimeoutSeconds = 30) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    do { $token = Get-MailpitVerificationToken $Email; if ($token) { return $token }; Start-Sleep -Seconds 1 } while ((Get-Date) -lt $deadline)
    throw 'SEED_MAILPIT_VERIFICATION_REQUIRED: local Mailpit token was not found.'
}

$seed = Read-JsonFile $SeedFile
Assert-LocalRuntimeConfiguration -Profile $Profile -GatewayUrl $GatewayUrl -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e'
Assert-LocalEndpoint $MailpitUrl
$null = Assert-LocalSeedDocument $seed
$accounts=@($seed.accounts); $state=Read-State; $stateAccounts=@($state.accounts)
$storedFixtureId=[string]$state.fixtureId
if (($storedFixtureId -or $stateAccounts.Count -gt 0) -and $storedFixtureId -ne [string]$seed.fixtureId) { throw 'SEED_STATE_FIXTURE_MISMATCH' }
foreach ($account in $accounts) {
    $known=@($stateAccounts | Where-Object { [string]$_.key -eq [string]$account.key })
    if ($known.Count -gt 1) { throw "SEED_STATE_ACCOUNT_DUPLICATE:$(Get-Slug $account)" }
    if ($known.Count -eq 1) {
        $emailProperty=$known[0].PSObject.Properties['email']
        $ownerProperty=$known[0].PSObject.Properties['fixtureOwner']
        if (-not $emailProperty -or [string]$emailProperty.Value -ine [string]$account.email -or -not $ownerProperty -or [string]$ownerProperty.Value -ne 'local-e2e') {
            throw "SEED_STATE_ACCOUNT_OWNER_MISMATCH:$(Get-Slug $account)"
        }
    } else {
        $emailMatch=@($stateAccounts | Where-Object { $_.PSObject.Properties['email'] -and [string]$_.email -ieq [string]$account.email })
        if ($emailMatch.Count -gt 0) { throw "SEED_STATE_ACCOUNT_KEY_MISMATCH:$(Get-Slug $account)" }
    }
}
$state.fixtureId=[string]$seed.fixtureId
if (-not $Execute) {
    [pscustomobject]@{ status='DRY_RUN'; fixtureId=$seed.fixtureId; target=$GatewayUrl.AbsoluteUri; accounts=$accounts.Count; inserted=0; updated=0; skipped=0; stateWrite=$false } | ConvertTo-Json -Compress; exit 0
}
if ($Cleanup) { throw 'CLEANUP_REQUIRES_EXPLICIT_RESOURCE_DELETE_PATHS' }
$sessions=@{}; $inserted=0; $updated=0; $skipped=0
foreach ($account in $accounts) {
    $slug=Get-Slug $account; $passwordName="TUTORNET_LOCAL_${slug}_PASSWORD"; $password=[Environment]::GetEnvironmentVariable($passwordName)
    if (-not $password) { throw "SEED_PASSWORD_ENV_REQUIRED:$passwordName" }
    $steps = @('register')
    $registration=Invoke-LocalApi 'POST' '/api/v1/auth/register' '' ([pscustomobject]@{ email=[string]$account.email; password=$password })
    if ($registration.Status -notin @(201,409)) { throw "SEED_REGISTER_FAILED:${slug}:$($registration.Status)" }
    $known=@($state.accounts | Where-Object { [string]$_.key -eq [string]$account.key })
    $registeredUserIdProperty = if ($registration.Body) { $registration.Body.PSObject.Properties['userId'] } else { $null }
    $registeredUserId = if ($registeredUserIdProperty -and $registeredUserIdProperty.Value) { [string]$registeredUserIdProperty.Value } else { '' }
    $knownUserId = if ($known.Count -eq 1 -and $known[0].PSObject.Properties['userId'] -and $known[0].PSObject.Properties['userId'].Value) { [string]$known[0].PSObject.Properties['userId'].Value } else { '' }
    if ($registration.Status -eq 201 -and -not $registeredUserId) { throw "SEED_REGISTRATION_USER_ID_REQUIRED:${slug}" }
    if ($registration.Status -eq 409 -and ($known.Count -ne 1 -or -not $knownUserId)) { throw "SEED_USER_ID_RECONCILIATION_REQUIRED:${slug}" }
    if ($registration.Status -eq 409 -and $registeredUserId -and $knownUserId -and $registeredUserId -ne $knownUserId) { throw "SEED_STATE_USER_ID_CONFLICT:${slug}" }
    if ($known.Count -eq 0) { $state.accounts += [pscustomobject]@{ key=[string]$account.key; email=[string]$account.email; userId=$registeredUserId; fixtureOwner='local-e2e' }; $inserted++ }
    else {
        if ($registration.Status -eq 201) {
            if ($known[0].PSObject.Properties['userId']) { $known[0].PSObject.Properties['userId'].Value = $registeredUserId }
            else { $known[0] | Add-Member -NotePropertyName userId -NotePropertyValue $registeredUserId }
        }
        $updated++
    }
    Save-State $state
    $verificationRequest=Invoke-LocalApi 'POST' '/api/v1/auth/verification/request' '' ([pscustomobject]@{ email=[string]$account.email })
    if ($verificationRequest.Status -in @(202,204)) {
        $steps += 'verification-request'
        $verificationToken=Wait-MailpitVerificationToken ([string]$account.email)
        $verificationConfirm=Invoke-LocalApi 'POST' '/api/v1/auth/verification/confirm' '' ([pscustomobject]@{ token=$verificationToken })
        if ($verificationConfirm.Status -notin @(204,409)) { throw "SEED_VERIFICATION_FAILED:${slug}:$($verificationConfirm.Status)" }
        $steps += 'verification-confirm'
    } elseif ($verificationRequest.Status -ne 409) { throw "SEED_VERIFICATION_REQUEST_FAILED:${slug}:$($verificationRequest.Status)" }
    if ($verificationRequest.Status -eq 409) { $steps += 'verification-confirm' }
    $steps += 'login'; $null = Assert-LocalSeedStepOrder $steps
    $login=Invoke-LocalApi 'POST' '/api/v1/auth/login' '' ([pscustomobject]@{ email=[string]$account.email; password=$password })
    if ($login.Status -ne 200 -or -not $login.Body.accessToken) { throw "SEED_LOGIN_FAILED:${slug}:$($login.Status)" }
    $sessions[$slug]=[string]$login.Body.accessToken
    if ($null -ne $account.profilePatch) {
        $profileResponse=Invoke-LocalApi 'PATCH' '/api/v1/profiles/me' $sessions[$slug] $account.profilePatch 'application/merge-patch+json'
        if ($profileResponse.Status -notin @(200,204)) { throw "SEED_PROFILE_FAILED:${slug}:$($profileResponse.Status)" }
    } else { $skipped++ }
    Save-State $state
}
[pscustomobject]@{ status='SEEDED'; fixtureId=$seed.fixtureId; target=$GatewayUrl.AbsoluteUri; accounts=$accounts.Count; inserted=$inserted; updated=$updated; skipped=$skipped; stateFile=$StateFile; cleanup='OWNED_IDS_ONLY;ACCOUNT_DELETE_NOT_SUPPORTED_BY_CONTRACT' } | ConvertTo-Json -Compress
