[CmdletBinding()]
param(
    [Parameter(Mandatory)][uri]$GatewayUrl,
    [Parameter(Mandatory)][ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })][string]$SeedFile,
    [string]$ResultsFile=(Join-Path $PSScriptRoot '.state\local-e2e-results.json'),
    [ValidateSet('local','test','local-test')][string]$Profile='local',
    [switch]$ExecuteSeed
)
Set-StrictMode -Version Latest; $ErrorActionPreference='Stop'
Import-Module (Join-Path $PSScriptRoot 'LocalE2E.psm1') -Force
function New-Check([string]$Id,[string]$Name,[string]$Method,[string]$Path,[int[]]$Expected,[string]$Status,[int]$Actual=0,[string]$Table='unknown',[string]$Persistence='NOT_VERIFIED',[string]$Events='NOT_VERIFIED',[string]$UI='NOT_VERIFIED') {
    [pscustomobject]@{ id=$Id; name=$Name; action="$Method $Path"; method=$Method; path=$Path; expectedStatus=$Expected; actualStatus=if($Actual){$Actual}else{$null}; status=$Status; tableOrEntity=$Table; expectedPersistence='REAL_DB_WRITE_OR_READBACK'; actualPersistence=$Persistence; events=$Events; ui=$UI }
}
function Invoke-Probe([string]$Method,[string]$Path,[object]$Body=$null,[int[]]$Expected=@()) {
    $request=@{Method=$Method;Uri=[uri]::new($GatewayUrl,$Path.TrimStart('/')).AbsoluteUri;UseBasicParsing=$true}; if($null -ne $Body){$request.ContentType='application/json';$request.Body=$Body|ConvertTo-Json -Compress}
    try{$r=Invoke-WebRequest @request; $s=[int]$r.StatusCode}catch{if($_.Exception.PSObject.Properties.Name -contains 'Response' -and $null -ne $_.Exception.Response){$s=[int]$_.Exception.Response.StatusCode.value__}else{return [pscustomobject]@{status='BLOCKED';actual=0}}}
    [pscustomobject]@{status=if($Expected -contains $s){'PASS'}else{'FAIL'};actual=$s}
}
$seed=Get-Content -LiteralPath $SeedFile -Raw|ConvertFrom-Json
try { Assert-LocalRuntimeConfiguration -Profile $Profile -GatewayUrl $GatewayUrl -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e'; Assert-LocalSeedDocument $seed } catch { throw }
$checks=@(); foreach($spec in @(@('E01','gateway-local-reachability','GET','/actuator/health',@(200)),@('E02','register-validation-boundary','POST','/api/v1/auth/register',@(400,422)),@('E03','login-validation-boundary','POST','/api/v1/auth/login',@(400,401,422)),@('E04','jwks-json-boundary','GET','/.well-known/jwks.json',@(200)))) { $p=Invoke-Probe $spec[2] $spec[3] ($(if($spec[2] -eq 'POST'){[pscustomobject]@{}}else{$null})) $spec[4]; $checks+=New-Check $spec[0] $spec[1] $spec[2] $spec[3] $spec[4] $p.status $p.actual }
foreach($i in 5..16){$id='E{0:D2}' -f $i;$checks+=New-Check $id 'mandatory-flow-requires-real-evidence' 'N/A' 'N/A' @() 'BLOCKED' 0 'not-run' 'NOT_VERIFIED' 'NOT_VERIFIED' 'NOT_VERIFIED'}
if($ExecuteSeed){& (Join-Path $PSScriptRoot 'seed-local-e2e.ps1') -GatewayUrl $GatewayUrl -SeedFile $SeedFile -Profile $Profile -Execute|Out-Null}
$overall=if(@($checks|Where-Object status -ne 'PASS').Count -eq 0){'PASS'}else{'BLOCKED'}
$result=[pscustomobject]@{schema='tutornet.local-e2e.results.v1';source=(git rev-parse HEAD 2>$null);target=$GatewayUrl.AbsoluteUri;profile=$Profile;overall=$overall;executedSeed=[bool]$ExecuteSeed;checks=@($checks);note='No status/readiness/UI-only evidence upgrades persistence E2E to PASS.'}
New-Item -ItemType Directory -Path (Split-Path -Parent $ResultsFile) -Force|Out-Null;$result|ConvertTo-Json -Depth 30|Set-Content -LiteralPath $ResultsFile -Encoding utf8;$result|ConvertTo-Json -Depth 30 -Compress
