Import-Module (Join-Path $PSScriptRoot '..\LocalE2E.psm1') -Force

Describe 'local reviewer bootstrap guards' {
    It 'accepts only an API-created and API-verified example.test fixture with a UUID' {
        $fixture = [pscustomobject]@{
            schema = 'tutornet.local-e2e.reviewer-fixture.v1'
            fixtureId = 'campaign-20261204-reviewer'
            reviewerUserId = '11111111-1111-1111-1111-111111111111'
            reviewerEmail = 'reviewer@example.test'
            createdBy = 'identity-api'
            verifiedBy = 'identity-api'
            roleSnapshot = @()
        }
        { Assert-LocalReviewerFixture -Fixture $fixture } | Should Not Throw
    }

    It 'rejects a fixture that claims direct SQL or protected role setup' {
        $fixture = [pscustomobject]@{
            schema = 'tutornet.local-e2e.reviewer-fixture.v1'
            fixtureId = 'campaign-20261204-reviewer'
            reviewerUserId = '11111111-1111-1111-1111-111111111111'
            reviewerEmail = 'reviewer@example.test'
            createdBy = 'sql'
            verifiedBy = 'identity-api'
            roleSnapshot = @()
        }
        $error = $null
        try { Assert-LocalReviewerFixture -Fixture $fixture } catch { $error = $_.Exception.Message }
        $error | Should Match '^REVIEWER_API_PROVENANCE_REQUIRED:'
    }

    It 'creates a dry-run plan with exactly one proposed ADMIN grant and no live operation' {
        $fixture = [pscustomobject]@{
            schema = 'tutornet.local-e2e.reviewer-fixture.v1'
            fixtureId = 'campaign-20261204-reviewer'
            reviewerUserId = '11111111-1111-1111-1111-111111111111'
            reviewerEmail = 'reviewer@example.test'
            createdBy = 'identity-api'
            verifiedBy = 'identity-api'
            roleSnapshot = @([pscustomobject]@{ role = 'LEARNER'; source = 'identity-api' })
        }
        $plan = New-LocalReviewerBootstrapPlan -Fixture $fixture -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e' -Profile 'local'
        $plan.status | Should Be 'DRY_RUN'
        $plan.liveEnabled | Should Be $false
        @($plan.proposedGrants).Count | Should Be 1
        $plan.proposedGrants[0].role | Should Be 'ADMIN'
        $plan.proposedGrants[0].status | Should Be 'PROPOSED'
        $plan.proposedGrants[0].execute | Should Be $false
        @($plan.requiredProof).Count | Should Be 3
        @($plan.requiredProof | Where-Object status -ne 'NOT_RUN').Count | Should Be 0
    }

    It 'rejects live mode until explicit owner approval is supplied' {
        $fixture = [pscustomobject]@{
            schema = 'tutornet.local-e2e.reviewer-fixture.v1'
            fixtureId = 'campaign-20261204-reviewer'
            reviewerUserId = '11111111-1111-1111-1111-111111111111'
            reviewerEmail = 'reviewer@example.test'
            createdBy = 'identity-api'
            verifiedBy = 'identity-api'
            roleSnapshot = @()
        }
        $error = $null
        try { New-LocalReviewerBootstrapPlan -Fixture $fixture -DatabaseTarget 'jdbc:postgresql://127.0.0.1:46432/identity_e2e' -Profile 'local' -Live } catch { $error = $_.Exception.Message }
        $error | Should Match '^REVIEWER_LIVE_DISABLED_UNTIL_OWNER_APPROVAL:'
    }

    It 'requires the isolated identity_e2e database, public schema, and identity_e2e owner contract' {
        $fixture = [pscustomobject]@{
            schema = 'tutornet.local-e2e.reviewer-fixture.v1'; fixtureId = 'reviewer'
            reviewerUserId = '11111111-1111-1111-1111-111111111111'; reviewerEmail = 'reviewer@example.test'
            createdBy = 'identity-api'; verifiedBy = 'identity-api'; roleSnapshot = @()
        }
        foreach ($args in @(
            @{ DatabaseTarget = 'jdbc:postgresql://127.0.0.1:46432/other_db' },
            @{ DatabaseTarget = 'jdbc:postgresql://127.0.0.1:46432/identity_e2e'; DatabaseSchema = 'other' },
            @{ DatabaseTarget = 'jdbc:postgresql://127.0.0.1:46432/identity_e2e'; DatabaseOwner = 'other' }
        )) {
            $error = $null
            try { New-LocalReviewerBootstrapPlan -Fixture $fixture @args -Profile 'local' } catch { $error = $_.Exception.Message }
            [string]::IsNullOrWhiteSpace($error) | Should Be $false
        }
    }
}
