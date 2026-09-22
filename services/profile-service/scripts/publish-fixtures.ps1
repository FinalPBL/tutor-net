$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
Get-Content -LiteralPath '.local/events.txt' | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:19092 --topic identity.user-events.v1 --property parse.key=true --property 'key.separator=|'
if ($LASTEXITCODE -ne 0) { throw 'Publishing fixtures failed' }
