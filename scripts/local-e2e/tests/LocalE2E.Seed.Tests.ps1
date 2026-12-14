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

    It 'rejects a stale fixture checkpoint before any API request' {
        $root = Join-Path $TestDrive 'stale-fixture'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        $seed = [pscustomobject]@{
            schema = 'tutornet.local-e2e.seed.v1'; fixtureId = 'requested-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.fixture@example.test' })
            opportunities = @(); posts = @(); comments = @(); offers = @()
        }
        $seed | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $seedPath -Encoding utf8
        [pscustomobject]@{
            schema = 'tutornet.local-e2e.state.v1'; owner = 'local-e2e'; fixtureId = 'stale-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.fixture@example.test'; userId = 'mock-user-id'; fixtureOwner = 'local-e2e' })
            resources = @()
        } | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $statePath -Encoding utf8
        $oldPassword = $env:TUTORNET_LOCAL_LEARNER_PASSWORD
        try {
            $env:TUTORNET_LOCAL_LEARNER_PASSWORD = 'synthetic-test-only'
            Mock Invoke-WebRequest { throw 'SEED_TEST_NETWORK_CALL_FORBIDDEN' }
            $failure = $null
            try { & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute | Out-Null } catch { $failure = $_.Exception.Message }
            $failure | Should Be 'SEED_STATE_FIXTURE_MISMATCH'
            Assert-MockCalled Invoke-WebRequest -Times 0 -Exactly
            ((Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json).fixtureId) | Should Be 'stale-fixture'
        } finally {
            if ($null -eq $oldPassword) { Remove-Item Env:TUTORNET_LOCAL_LEARNER_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_LEARNER_PASSWORD = $oldPassword }
        }
    }

    It 'rejects an account checkpoint owned by a different email before any API request' {
        $root = Join-Path $TestDrive 'account-owner'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        $seed = [pscustomobject]@{
            schema = 'tutornet.local-e2e.seed.v1'; fixtureId = 'matching-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.current@example.test' })
            opportunities = @(); posts = @(); comments = @(); offers = @()
        }
        $seed | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $seedPath -Encoding utf8
        [pscustomobject]@{
            schema = 'tutornet.local-e2e.state.v1'; owner = 'local-e2e'; fixtureId = 'matching-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.other@example.test'; userId = 'mock-user-id'; fixtureOwner = 'local-e2e' })
            resources = @()
        } | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $statePath -Encoding utf8
        $oldPassword = $env:TUTORNET_LOCAL_LEARNER_PASSWORD
        try {
            $env:TUTORNET_LOCAL_LEARNER_PASSWORD = 'synthetic-test-only'
            Mock Invoke-WebRequest { throw 'SEED_TEST_NETWORK_CALL_FORBIDDEN' }
            $failure = $null
            try { & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute | Out-Null } catch { $failure = $_.Exception.Message }
            $failure | Should Be 'SEED_STATE_ACCOUNT_OWNER_MISMATCH:LEARNER'
            Assert-MockCalled Invoke-WebRequest -Times 0 -Exactly
            ((Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json).accounts[0].email) | Should Be 'learner.other@example.test'
        } finally {
            if ($null -eq $oldPassword) { Remove-Item Env:TUTORNET_LOCAL_LEARNER_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_LEARNER_PASSWORD = $oldPassword }
        }
    }

    It 'rejects an account checkpoint with a foreign fixture owner before any API request' {
        $root = Join-Path $TestDrive 'foreign-account-owner'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        $seed = [pscustomobject]@{
            schema = 'tutornet.local-e2e.seed.v1'; fixtureId = 'matching-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.current@example.test' })
            opportunities = @(); posts = @(); comments = @(); offers = @()
        }
        $seed | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $seedPath -Encoding utf8
        [pscustomobject]@{
            schema = 'tutornet.local-e2e.state.v1'; owner = 'local-e2e'; fixtureId = 'matching-fixture'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.current@example.test'; userId = 'mock-user-id'; fixtureOwner = 'another-fixture' })
            resources = @()
        } | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $statePath -Encoding utf8
        $oldPassword = $env:TUTORNET_LOCAL_LEARNER_PASSWORD
        try {
            $env:TUTORNET_LOCAL_LEARNER_PASSWORD = 'synthetic-test-only'
            Mock Invoke-WebRequest { throw 'SEED_TEST_NETWORK_CALL_FORBIDDEN' }
            $failure = $null
            try { & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute | Out-Null } catch { $failure = $_.Exception.Message }
            $failure | Should Be 'SEED_STATE_ACCOUNT_OWNER_MISMATCH:LEARNER'
            Assert-MockCalled Invoke-WebRequest -Times 0 -Exactly
            ((Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json).accounts[0].fixtureOwner) | Should Be 'another-fixture'
        } finally {
            if ($null -eq $oldPassword) { Remove-Item Env:TUTORNET_LOCAL_LEARNER_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_LEARNER_PASSWORD = $oldPassword }
        }
    }

    It 'recovers a conflicting new registration ID on retry after a failed verification step' {
        $root = Join-Path $TestDrive 'repeat-run'; New-Item -ItemType Directory -Path $root | Out-Null
        $seedPath = Join-Path $root 'fixture.json'; $statePath = Join-Path $root 'state.json'
        $seed = [pscustomobject]@{
            schema = 'tutornet.local-e2e.seed.v1'
            fixtureId = 'repeat-run-test'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.repeat@example.test'; profilePatch = [pscustomobject]@{ fullName = 'Repeat Run Learner' } })
            opportunities = @(); posts = @(); comments = @(); offers = @()
        }
        $seed | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $seedPath -Encoding utf8
        $expectedUserId = 'mock-registration-user-id'
        [pscustomobject]@{
            schema = 'tutornet.local-e2e.state.v1'; owner = 'local-e2e'; fixtureId = 'repeat-run-test'
            accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner.repeat@example.test'; userId = 'stale-mock-user-id'; fixtureOwner = 'local-e2e' })
            resources = @()
        } | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $statePath -Encoding utf8
        $oldPassword = $env:TUTORNET_LOCAL_LEARNER_PASSWORD
        $global:seedRequestTrace = @()
        $global:seedRegisterCount = 0
        $global:seedVerificationCount = 0
        $global:expectedMockUserId = $expectedUserId
        try {
            $env:TUTORNET_LOCAL_LEARNER_PASSWORD = 'synthetic-test-only'
            Mock Invoke-WebRequest {
                $requestUri = [uri]$Uri
                $global:seedRequestTrace += "$Method $($requestUri.AbsolutePath)"
                if ($Uri -match '/api/v1/auth/register$') {
                    $global:seedRegisterCount++
                    if ($global:seedRegisterCount -eq 1) { return [pscustomobject]@{ StatusCode = 201; Content = ([pscustomobject]@{ userId = $global:expectedMockUserId; accountId = 'mock-account-id' } | ConvertTo-Json -Compress) } }
                    return [pscustomobject]@{ StatusCode = 409; Content = ([pscustomobject]@{ error = 'account already exists' } | ConvertTo-Json -Compress) }
                }
                if ($Uri -match '/api/v1/auth/verification/request$') {
                    $global:seedVerificationCount++
                    if ($global:seedVerificationCount -eq 1) { return [pscustomobject]@{ StatusCode = 500; Content = '' } }
                    return [pscustomobject]@{ StatusCode = 409; Content = '' }
                }
                if ($Uri -match '/api/v1/auth/login$') { return [pscustomobject]@{ StatusCode = 200; Content = ([pscustomobject]@{ accessToken = 'mock-only-token' } | ConvertTo-Json -Compress) } }
                if ($Uri -match '/api/v1/profiles/me$') { return [pscustomobject]@{ StatusCode = 204; Content = '' } }
                throw 'SEED_TEST_UNEXPECTED_API_REQUEST'
            }

            $firstFailure = $null
            try { & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute | Out-Null } catch { $firstFailure = $_.Exception.Message }
            $firstFailure | Should Be 'SEED_VERIFICATION_REQUEST_FAILED:LEARNER:500'
            $firstState = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
            @($firstState.accounts).Count | Should Be 1
            $firstState.accounts[0].userId | Should Be $expectedUserId
            $second = & (Join-Path $PSScriptRoot '..\seed-local-e2e.ps1') -GatewayUrl 'http://127.0.0.1:18080' -SeedFile $seedPath -StateFile $statePath -Execute

            @($second).Count | Should Be 1
            ($second | ConvertFrom-Json).updated | Should Be 1
            $state = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
            @($state.accounts).Count | Should Be 1
            $state.accounts[0].userId | Should Be $expectedUserId
            $global:seedRequestTrace.Count | Should Be 6
            $global:seedRequestTrace[0] | Should Be 'POST /api/v1/auth/register'
            $global:seedRequestTrace[1] | Should Be 'POST /api/v1/auth/verification/request'
            $global:seedRequestTrace[2] | Should Be 'POST /api/v1/auth/register'
            $global:seedRequestTrace[3] | Should Be 'POST /api/v1/auth/verification/request'
            $global:seedRequestTrace[4] | Should Be 'POST /api/v1/auth/login'
            $global:seedRequestTrace[5] | Should Be 'PATCH /api/v1/profiles/me'
            Assert-MockCalled Invoke-WebRequest -Times 6 -Exactly
        } finally {
            if ($null -eq $oldPassword) { Remove-Item Env:TUTORNET_LOCAL_LEARNER_PASSWORD -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_LEARNER_PASSWORD = $oldPassword }
            Remove-Variable seedRequestTrace -Scope Global -ErrorAction SilentlyContinue
            Remove-Variable seedRegisterCount -Scope Global -ErrorAction SilentlyContinue
            Remove-Variable seedVerificationCount -Scope Global -ErrorAction SilentlyContinue
            Remove-Variable expectedMockUserId -Scope Global -ErrorAction SilentlyContinue
        }
    }
}
