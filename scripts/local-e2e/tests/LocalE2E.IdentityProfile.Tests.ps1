Describe 'identity-profile local adapter' {
    It 'preserves the owned compose runtime by default' {
        $runner = Get-Content -LiteralPath (Join-Path $PSScriptRoot '..\..\..\integration-tests\identity-profile-e2e\run.ps1') -Raw
        $runner | Should Match '\[switch\]\$TeardownOwnedRuntime'
        $runner | Should Match "Write-RuntimeOwnershipReceipt 'PRESERVED'"
        $runner | Should Match 'docker compose @composeArgs stop'
        $runner | Should Not Match 'docker compose @composeArgs down --remove-orphans'
    }

    It 'fails closed without executing the existing runtime harness' {
        $resultPath = Join-Path $TestDrive 'identity-profile.json'
        & (Join-Path $PSScriptRoot '..\run-identity-profile-local.ps1') -ResultsFile $resultPath | Out-Null
        $result = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
        $result.overall | Should Be 'BLOCKED'
        (@($result.checks | Where-Object { $_.status -eq 'PASS' }).Count) | Should Be 0
        $result.execution | Should Be 'NOT_REQUESTED'
    }
}
