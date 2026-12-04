Describe 'run-local-e2e entrypoint' {
    It 'reports blocked instead of passing when the local gateway is unavailable' {
        $root = Join-Path $TestDrive 'run'; New-Item -ItemType Directory -Path $root | Out-Null
        $resultPath = Join-Path $root 'result.json'; $seedPath = Join-Path $root 'fixture.json'
        Get-Content (Join-Path $PSScriptRoot '..\fixture-manifest.json') -Raw | Set-Content $seedPath -Encoding utf8
        & (Join-Path $PSScriptRoot '..\run-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:1' -SeedFile $seedPath -ResultsFile $resultPath | Out-Null
        $result = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
        $result.overall | Should Be 'BLOCKED'
        (@($result.checks | Where-Object { $_.status -eq 'PASS' }).Count) | Should Be 0
    }
}
