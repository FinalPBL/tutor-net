Describe 'seed-local-e2e entrypoint' {
    It 'dry-runs without network or state mutation' {
        $root = Join-Path $TestDrive 'seed'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        Get-Content (Join-Path $PSScriptRoot '..\fixture-manifest.json') -Raw | Set-Content $seedPath -Encoding utf8
        $output = & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath
        ($output -join "`n") | Should Match '"status":"DRY_RUN"'
        (Test-Path -LiteralPath $statePath) | Should Be $false
    }
}
