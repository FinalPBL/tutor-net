[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [uri] $GatewayUrl,

    [Parameter(Mandatory)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string] $SeedFile,

    [string] $StateFile = (Join-Path $PSScriptRoot 'demo-seed-state.json'),

    [switch] $Execute,

    [switch] $AllowHttp
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Read-JsonFile([string] $Path) {
    Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json
}

function Get-AccountSlug([object] $Account) {
    if ([string]::IsNullOrWhiteSpace([string] $Account.name)) {
        throw 'Each seed account requires a name.'
    }
    return ([string] $Account.name).ToUpperInvariant() -replace '[^A-Z0-9]', '_'
}

function Assert-NoSecretsInSeed([string] $Path) {
    $raw = Get-Content -LiteralPath $Path -Raw
    if ($raw -match '(?i)"(password|accessToken|refreshToken|verificationToken|sessionToken|secret|privateKey)"\s*:') {
        throw "Seed input contains a credential/token field. Supply passwords and verification tokens through environment variables only: $Path"
    }
}

function Join-GatewayPath([uri] $Base, [string] $Path) {
    return [uri]::new($Base, $Path.TrimStart('/')).AbsoluteUri
}

function Invoke-Gateway([string] $Method, [string] $Path, [string] $AccessToken, [object] $Body = $null, [string] $ContentType = 'application/json') {
    $headers = @{}
    if (-not [string]::IsNullOrWhiteSpace($AccessToken)) {
        $headers.Authorization = "Bearer $AccessToken"
    }
    $request = @{
        Method             = $Method
        Uri                = (Join-GatewayPath $GatewayUrl $Path)
        Headers            = $headers
        UseBasicParsing    = $true
        SkipHttpErrorCheck = $true
    }
    if ($null -ne $Body) {
        $request.ContentType = $ContentType
        $request.Body = if ($Body -is [string]) { $Body } else { $Body | ConvertTo-Json -Depth 30 -Compress }
    }
    $response = Invoke-WebRequest @request
    $parsed = $null
    if (-not [string]::IsNullOrWhiteSpace($response.Content)) {
        try { $parsed = $response.Content | ConvertFrom-Json } catch { $parsed = $response.Content }
    }
    [pscustomobject]@{ Status = [int] $response.StatusCode; Body = $parsed }
}

function Save-State([object] $State) {
    $parent = Split-Path -Parent $StateFile
    if (-not [string]::IsNullOrWhiteSpace($parent)) {
        New-Item -ItemType Directory -Path $parent -Force | Out-Null
    }
    $State | ConvertTo-Json -Depth 30 | Set-Content -LiteralPath $StateFile -Encoding utf8
}

function Get-State {
    if (Test-Path -LiteralPath $StateFile -PathType Leaf) {
        $existing = Read-JsonFile $StateFile
        if ($existing.version -ne 1) { throw "Unsupported seed state version in $StateFile" }
        return $existing
    }
    return [pscustomobject]@{ version = 1; accounts = [pscustomobject]@{}; resources = [pscustomobject]@{} }
}

function Set-StateProperty([object] $Object, [string] $Name, [object] $Value) {
    $Object | Add-Member -NotePropertyName $Name -NotePropertyValue $Value -Force
}

if (-not $AllowHttp -and $GatewayUrl.Scheme -ne 'https') {
    throw 'GatewayUrl must use HTTPS. Pass -AllowHttp only for an explicitly approved non-production test endpoint.'
}
if ([string]::IsNullOrWhiteSpace($GatewayUrl.AbsolutePath) -eq $false -and $GatewayUrl.AbsolutePath -ne '/') {
    throw 'GatewayUrl must be an origin, without a path prefix.'
}
Assert-NoSecretsInSeed $SeedFile
$seed = Read-JsonFile $SeedFile
$state = Get-State

$accounts = @($seed.accounts)
$opportunities = @($seed.opportunities)
$posts = @($seed.posts)
$comments = @($seed.comments)
$offers = @($seed.offers)

if (-not $Execute) {
    Write-Output ("DRY_RUN endpoint={0} accounts={1} profiles={2} opportunities={3} posts={4} comments={5} offers={6}" -f `
        $GatewayUrl.AbsoluteUri, $accounts.Count, (@($accounts | Where-Object { $null -ne $_.profilePatch }).Count),
        $opportunities.Count, $posts.Count, $comments.Count, $offers.Count)
    Write-Output 'No network request or state file write was performed. Re-run with -Execute after AWS authorization and owner-approved input are available.'
    exit 0
}

if ($accounts.Count -eq 0) { throw 'Seed input must contain at least one account.' }

$sessions = @{}
foreach ($account in $accounts) {
    $slug = Get-AccountSlug $account
    $passwordName = "TUTORNET_DEMO_${slug}_PASSWORD"
    $verificationName = "TUTORNET_DEMO_${slug}_VERIFICATION_TOKEN"
    $password = [Environment]::GetEnvironmentVariable($passwordName)
    if ([string]::IsNullOrWhiteSpace($password)) { throw "Missing password environment variable $passwordName" }
    $email = ([string] $account.email).Trim()
    if ([string]::IsNullOrWhiteSpace($email)) { throw "Account $slug requires an email." }

    $registration = Invoke-Gateway 'POST' '/api/v1/auth/register' '' ([pscustomobject]@{ email = $email; password = $password })
    if ($registration.Status -notin @(201, 409)) {
        throw "Registration failed for $slug with HTTP $($registration.Status)."
    }
    if ($registration.Status -eq 201 -and $registration.Body.userId) {
        Set-StateProperty $state.accounts $slug ([pscustomobject]@{ email = $email; userId = [string] $registration.Body.userId; registered = $true; verified = $false })
        Save-State $state
    }

    $verification = [Environment]::GetEnvironmentVariable($verificationName)
    if (-not [string]::IsNullOrWhiteSpace($verification)) {
        $confirmed = Invoke-Gateway 'POST' '/api/v1/auth/verification/confirm' '' ([pscustomobject]@{ token = $verification })
        if ($confirmed.Status -notin @(204, 400)) {
            throw "Verification failed for $slug with HTTP $($confirmed.Status)."
        }
        if ($confirmed.Status -eq 204) {
            $accountState = $state.accounts.$slug
            if ($null -eq $accountState) { $accountState = [pscustomobject]@{ email = $email } }
            Set-StateProperty $state.accounts $slug ([pscustomobject]@{ email = $email; userId = $accountState.userId; registered = $true; verified = $true })
            Save-State $state
        }
    }

    $login = Invoke-Gateway 'POST' '/api/v1/auth/login' '' ([pscustomobject]@{ email = $email; password = $password })
    if ($login.Status -ne 200 -or [string]::IsNullOrWhiteSpace([string] $login.Body.accessToken)) {
        throw "Login failed for $slug with HTTP $($login.Status). Provide the mailbox verification token or use the approved password-reset flow."
    }
    $sessions[$slug] = [pscustomobject]@{ AccessToken = [string] $login.Body.accessToken; Email = $email }
}

foreach ($account in $accounts) {
    $slug = Get-AccountSlug $account
    $session = $sessions[$slug]
    if ($null -ne $account.profilePatch) {
        $profile = Invoke-Gateway 'PATCH' '/api/v1/profiles/me' $session.AccessToken $account.profilePatch 'application/merge-patch+json'
        if ($profile.Status -notin @(200, 204)) { throw "Profile patch failed for $slug with HTTP $($profile.Status)." }
    }
}

foreach ($item in $opportunities) {
    if ([string]::IsNullOrWhiteSpace([string] $item.key) -or [string]::IsNullOrWhiteSpace([string] $item.owner)) { throw 'Each opportunity requires key and owner.' }
    $owner = ([string] $item.owner).ToUpperInvariant() -replace '[^A-Z0-9]', '_'
    $session = $sessions[$owner]
    if ($null -eq $session) { throw "Opportunity owner $owner is not in accounts." }
    $resource = $state.resources.([string] $item.key)
    if ($null -eq $resource -or [string]::IsNullOrWhiteSpace([string] $resource.id)) {
        $created = Invoke-Gateway 'POST' '/api/v1/opportunities' $session.AccessToken $item.payload
        if ($created.Status -ne 201) { throw "Opportunity $($item.key) failed with HTTP $($created.Status)." }
        Set-StateProperty $state.resources ([string] $item.key) ([pscustomobject]@{ type = 'opportunity'; id = [string] $created.Body.id; owner = $owner })
        Save-State $state
    } else {
        $read = Invoke-Gateway 'GET' ("/api/v1/opportunities/{0}" -f $resource.id) $session.AccessToken
        if ($read.Status -ne 200) { throw "Stored opportunity $($item.key) could not be read (HTTP $($read.Status))." }
    }
}

foreach ($item in $posts) {
    if ([string]::IsNullOrWhiteSpace([string] $item.key) -or [string]::IsNullOrWhiteSpace([string] $item.owner)) { throw 'Each post requires key and owner.' }
    $owner = ([string] $item.owner).ToUpperInvariant() -replace '[^A-Z0-9]', '_'
    $session = $sessions[$owner]
    $resource = $state.resources.([string] $item.key)
    if ($null -eq $resource -or [string]::IsNullOrWhiteSpace([string] $resource.id)) {
        $created = Invoke-Gateway 'POST' '/api/v1/posts' $session.AccessToken $item.payload
        if ($created.Status -ne 201) { throw "Post $($item.key) failed with HTTP $($created.Status)." }
        Set-StateProperty $state.resources ([string] $item.key) ([pscustomobject]@{ type = 'post'; id = [string] $created.Body.id; owner = $owner })
        Save-State $state
    } else {
        $read = Invoke-Gateway 'GET' ("/api/v1/posts/{0}" -f $resource.id) $session.AccessToken
        if ($read.Status -ne 200) { throw "Stored post $($item.key) could not be read (HTTP $($read.Status))." }
    }
}

foreach ($item in $comments) {
    $post = $state.resources.([string] $item.post)
    $owner = ([string] $item.owner).ToUpperInvariant() -replace '[^A-Z0-9]', '_'
    if ($null -eq $post -or $post.type -ne 'post' -or $null -eq $sessions[$owner]) { throw "Comment $($item.key) references an unknown post or owner." }
    $resource = $state.resources.([string] $item.key)
    if ($null -eq $resource -or [string]::IsNullOrWhiteSpace([string] $resource.id)) {
        $created = Invoke-Gateway 'POST' ("/api/v1/posts/{0}/comments" -f $post.id) $sessions[$owner].AccessToken $item.payload
        if ($created.Status -ne 201) { throw "Comment $($item.key) failed with HTTP $($created.Status)." }
        Set-StateProperty $state.resources ([string] $item.key) ([pscustomobject]@{ type = 'comment'; id = [string] $created.Body.id; owner = $owner })
        Save-State $state
    }
}

foreach ($item in $offers) {
    $opportunity = $state.resources.([string] $item.opportunity)
    $owner = ([string] $item.owner).ToUpperInvariant() -replace '[^A-Z0-9]', '_'
    if ($null -eq $opportunity -or $opportunity.type -ne 'opportunity' -or $null -eq $sessions[$owner]) { throw "Offer $($item.key) references an unknown opportunity or owner." }
    $resource = $state.resources.([string] $item.key)
    if ($null -eq $resource -or [string]::IsNullOrWhiteSpace([string] $resource.id)) {
        $created = Invoke-Gateway 'POST' ("/api/v1/opportunities/{0}/offers" -f $opportunity.id) $sessions[$owner].AccessToken $item.payload
        if ($created.Status -ne 201) { throw "Offer $($item.key) failed with HTTP $($created.Status)." }
        Set-StateProperty $state.resources ([string] $item.key) ([pscustomobject]@{ type = 'offer'; id = [string] $created.Body.id; owner = $owner })
        Save-State $state
    }
}

Save-State $state
Write-Output ("SEEDED endpoint={0} accounts={1} resources={2} state={3}" -f $GatewayUrl.AbsoluteUri, $accounts.Count, @($state.resources.PSObject.Properties).Count, $StateFile)
