param([string]$BaseUrl = 'http://localhost:8083')
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$fixtureTokens = Get-Content -LiteralPath '.local/tokens.json' -Raw | ConvertFrom-Json
$start = New-Object System.Diagnostics.ProcessStartInfo
$start.FileName = 'docker'
$start.Arguments = 'compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:19092 --topic profile.events.v1 --from-beginning --max-messages 1 --timeout-ms 15000'
$start.UseShellExecute = $false
$start.CreateNoWindow = $true
$start.RedirectStandardOutput = $true
$start.RedirectStandardError = $true
$consumer = [System.Diagnostics.Process]::Start($start)
$stdout = $consumer.StandardOutput.ReadToEndAsync()
$stderr = $consumer.StandardError.ReadToEndAsync()
if (-not $consumer.WaitForExit(25000)) { $consumer.Kill(); throw 'Consumer timed out' }
$stderr.Result | Set-Content -LiteralPath '.local/projection-consumer.log'
if ($consumer.ExitCode -ne 0) { throw 'No profile event consumed; check app/outbox/Kafka' }
$records = $stdout.Result -split "`n"
$consumer.Dispose()
$record = $records | Where-Object { $_ -match '^\{' } | Select-Object -First 1 | ConvertFrom-Json
if (-not $record.payload.userId) { throw 'Event contract is invalid' }
$response = Invoke-RestMethod -Uri "$BaseUrl/internal/v1/profiles/$($record.payload.userId)" -Headers @{ Authorization = "Bearer $($fixtureTokens.serviceToken)" }
if ($response.userId -ne $record.payload.userId) { throw 'Projection response userId mismatch' }
[pscustomobject]@{eventId=$record.eventId; userId=$response.userId; tutorPublic=$response.tutorPublic; result='PASS'} | ConvertTo-Json | Set-Content -LiteralPath '.local/projection-check.json'
Write-Host 'PASS: Kafka event -> service JWT -> current Profile projection. No token printed.'
