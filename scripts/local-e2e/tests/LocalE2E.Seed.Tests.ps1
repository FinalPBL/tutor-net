Describe 'seed-local-e2e entrypoint' {
    It 'dry-runs without network or state mutation' {
        $root = Join-Path $TestDrive 'seed'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        Get-Content (Join-Path $PSScriptRoot '..\fixture-manifest.json') -Raw | Set-Content $seedPath -Encoding utf8
        $output = & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath
        @($output).Count | Should Be 1
        ($output -join "`n") | Should Match '"status":"DRY_RUN"'
        (Test-Path -LiteralPath $statePath) | Should Be $false
    }

    It 'rejects unsupported cleanup before any API request' {
        $root = Join-Path $TestDrive 'cleanup'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        Get-Content (Join-Path $PSScriptRoot '..\fixture-manifest.json') -Raw | Set-Content $seedPath -Encoding utf8
        $oldLearnerPassword = $env:TUTORNET_LOCAL_LEARNER_PASSWORD
        $oldTutorPassword = $env:TUTORNET_LOCAL_TUTOR_PASSWORD
        try {
            $env:TUTORNET_LOCAL_LEARNER_PASSWORD = 'synthetic-test-only'
            $env:TUTORNET_LOCAL_TUTOR_PASSWORD = 'synthetic-test-only'
            Mock Invoke-WebRequest { throw 'SEED_TEST_NETWORK_CALL_FORBIDDEN' }
            $failure = $null
            try {
                & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute -Cleanup | Out-Null
            } catch { $failure = $_.Exception.Message }
            $failure | Should Be 'CLEANUP_REQUIRES_EXPLICIT_RESOURCE_DELETE_PATHS'
            Assert-MockCalled Invoke-WebRequest -Times 0 -Exactly
            (Test-Path -LiteralPath $statePath) | Should Be $false
        } finally {
            if ($null -eq $oldLearnerPassword) { Remove-Item Env:TUTORNET_LOCAL_LEARNER_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_LEARNER_PASSWORD = $oldLearnerPassword }
            if ($null -eq $oldTutorPassword) { Remove-Item Env:TUTORNET_LOCAL_TUTOR_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_TUTOR_PASSWORD = $oldTutorPassword }
        }
    }
}
