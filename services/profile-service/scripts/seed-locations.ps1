$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
Get-Content -LiteralPath 'scripts/seed-locations.sql' -Raw | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U profile_local -d profile_template
if ($LASTEXITCODE -ne 0) { throw 'Location seed failed' }
