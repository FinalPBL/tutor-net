Import-Module (Join-Path $PSScriptRoot '..\LocalE2E.psm1') -Force

Describe 'local E2E contract' {
    It 'rejects cloud-looking runtime configuration' {
        { Assert-LocalRuntimeConfiguration -Profile 'local' -GatewayUrl ([uri]'http://127.0.0.1:48589') -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e' } | Should Not Throw
        $threw = $false
        try { Assert-LocalRuntimeConfiguration -Profile 'prod' -GatewayUrl ([uri]'http://127.0.0.1:48589') -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e' } catch { $threw = $true }
        $threw | Should Be $true
        $threw = $false
        try { Assert-LocalRuntimeConfiguration -Profile 'local' -GatewayUrl ([uri]'https://api.example.com') -DatabaseTarget 'jdbc:postgresql://prod.example/tutornet' } catch { $threw = $true }
        $threw | Should Be $true
    }

    It 'requires deterministic manifest metadata' {
        $seed = [pscustomobject]@{ schema = 'tutornet.local-e2e.seed.v1'; fixtureId = 'campaign-20261204'; accounts = @([pscustomobject]@{ key = 'learner'; email = 'learner@example.test' }) }
        { Assert-LocalSeedDocument $seed } | Should Not Throw
        $seed.fixtureId | Should Be 'campaign-20261204'
    }
}
