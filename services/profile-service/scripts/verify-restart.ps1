param([string]$BaseUrl = 'http://localhost:8083')
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
function Run-Docker([string]$Arguments) {
    $start = New-Object System.Diagnostics.ProcessStartInfo
    $start.FileName = 'docker'
    $start.Arguments = $Arguments
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    $process = [System.Diagnostics.Process]::Start($start)
    $out = $process.StandardOutput.ReadToEndAsync()
    $err = $process.StandardError.ReadToEndAsync()
    if (-not $process.WaitForExit(30000)) { $process.Kill(); throw 'Docker command timed out' }
    if ($process.ExitCode -ne 0) { throw 'Docker command failed; check compose state' }
    $value = $out.Result.Trim()
    $process.Dispose()
    return $value
}
$tokens = Get-Content -LiteralPath '.local/tokens.json' -Raw | ConvertFrom-Json
$auth = @{Authorization="Bearer $($tokens.tutorToken)"}
$before = Invoke-RestMethod -Uri "$BaseUrl/api/v1/profiles/me" -Headers $auth | ConvertTo-Json -Depth 50 -Compress
$beforeCounts = Run-Docker 'compose exec -T postgres psql -U profile_local -d profile_template -Atc "SELECT (SELECT count(*) FROM user_profiles),(SELECT count(*) FROM platform_outbox_event);"'
$null = Run-Docker 'compose restart app'
$ready = $false
for ($attempt=0; $attempt -lt 60; $attempt++) {
    try { if ((Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -TimeoutSec 2).status -eq 'UP') { $ready=$true; break } } catch {}
    Start-Sleep -Milliseconds 500
}
if (-not $ready) { throw 'App did not become healthy after restart' }
& (Join-Path $PSScriptRoot 'publish-fixtures.ps1')
Start-Sleep -Seconds 3
$after = Invoke-RestMethod -Uri "$BaseUrl/api/v1/profiles/me" -Headers $auth | ConvertTo-Json -Depth 50 -Compress
$afterCounts = Run-Docker 'compose exec -T postgres psql -U profile_local -d profile_template -Atc "SELECT (SELECT count(*) FROM user_profiles),(SELECT count(*) FROM platform_outbox_event);"'
if ($before -ne $after -or $beforeCounts -ne $afterCounts) { throw 'Profile or idempotency counts changed across restart/replay' }
[pscustomobject]@{result='PASS'; profileUnchanged=$true; countsBefore=$beforeCounts; countsAfter=$afterCounts; checkedAt=[DateTime]::UtcNow.ToString('o')} | ConvertTo-Json | Set-Content -LiteralPath '.local/restart-check.json'
Write-Host 'PASS: app restart preserves profile; replay creates no duplicate profile/outbox.'
