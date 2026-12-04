Describe 'identity-profile local adapter' {
    It 'fails closed without executing the existing runtime harness' {
        $resultPath = Join-Path $TestDrive 'identity-profile.json'
        & (Join-Path $PSScriptRoot '..\run-identity-profile-local.ps1') -ResultsFile $resultPath | Out-Null
        $result = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
        $result.overall | Should Be 'BLOCKED'
        (@($result.checks | Where-Object { $_.status -eq 'PASS' }).Count) | Should Be 0
        $result.execution | Should Be 'NOT_REQUESTED'
    }
}
