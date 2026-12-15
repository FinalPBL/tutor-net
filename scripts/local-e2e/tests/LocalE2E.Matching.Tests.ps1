$runner = Join-Path $PSScriptRoot '../run-ai-matching-local.ps1'
Import-Module (Join-Path $PSScriptRoot '../LocalE2E.psm1') -Force
$earlier = '10000000-0000-0000-0000-000000000001'
$later = '10000000-0000-0000-0000-000000000002'

Describe 'local AI matching acceptance runner' {
    $parameters = @{
        SubjectId = '20000000-0000-0000-0000-000000000001'
        GradeId = '30000000-0000-0000-0000-000000000001'
        ExpectedTutorOrder = @($later, $earlier)
        StateFile = (Join-Path $TestDrive 'seed.json')
    }
    It 'plans without creating seed state or claiming inference' {
        $result = & $runner @parameters | ConvertFrom-Json
        $result.status | Should Be 'DRY_RUN'
        $result.authenticatedJourney | Should Be 'NOT_RUN'
        $result.candidateCount | Should Be 2
        (Test-Path -LiteralPath $parameters.StateFile) | Should Be $false
    }

    It 'rejects a non-loopback Gateway or mailbox even for dry runs' {
        { & $runner @parameters -GatewayUrl 'https://api.example.com' } | Should Throw 'LOCAL_TARGET_REQUIRED'
        { & $runner @parameters -MailpitUrl 'https://mail.example.com' } | Should Throw 'LOCAL_TARGET_REQUIRED'
    }

    It 'requires a distinct non-baseline order to prove rank changed' {
        $invalid = $parameters.Clone()
        $invalid.ExpectedTutorOrder = @($earlier, $later)
        { & $runner @invalid } | Should Throw 'AI_FIXTURE_EXPECTED_ORDER_EQUALS_BASELINE'
        $invalid.ExpectedTutorOrder = @($earlier, $earlier)
        { & $runner @invalid } | Should Throw 'AI_FIXTURE_INVALID_TUTOR_IDS'
    }

    It 'requires isolated candidate pool confirmation before execute' {
        Mock Invoke-WebRequest { throw 'NETWORK_NOT_ALLOWED_IN_UNIT_TEST' }
        { & $runner @parameters -Execute } | Should Throw 'AI_FIXTURE_ISOLATED_CANDIDATE_POOL_REQUIRED'
    }

    It 'rejects a PIT continuation or mismatched frozen total' {
        $fixture = Get-Content -LiteralPath (Join-Path $PSScriptRoot '../ai-matching-fixture.json') -Raw |
            ConvertFrom-Json
        $profiles = $fixture.matching.expectedProfiles
        $snapshot = [pscustomobject]@{ total = 2; nextCursor = 'continuation'; items = @(
            [pscustomobject]@{ id = $earlier; profile = $profiles[1] },
            [pscustomobject]@{ id = $later; profile = $profiles[0] }
        ) }
        { Assert-LocalMatchingProjection -Page $snapshot -TutorOrder @($later, $earlier) -Profiles $profiles } |
            Should Throw 'AI_FIXTURE_SEARCH_SNAPSHOT_MISMATCH'
        $snapshot.nextCursor = $null
        $snapshot.total = 3
        { Assert-LocalMatchingProjection -Page $snapshot -TutorOrder @($later, $earlier) -Profiles $profiles } |
            Should Throw 'AI_FIXTURE_SEARCH_SNAPSHOT_MISMATCH'
        $snapshot.total = 2
        { Assert-LocalMatchingProjection -Page $snapshot -TutorOrder @($later, $earlier) -Profiles $profiles } |
            Should Not Throw
        $snapshot.PSObject.Properties.Remove('nextCursor')
        { Assert-LocalMatchingProjection -Page $snapshot -TutorOrder @($later, $earlier) -Profiles $profiles } |
            Should Throw 'AI_FIXTURE_SEARCH_SNAPSHOT_MISMATCH'
    }

    It 'rejects a different biography even for the correct ID and synthetic name' {
        $fixture = Get-Content -LiteralPath (Join-Path $PSScriptRoot '../ai-matching-fixture.json') -Raw |
            ConvertFrom-Json
        $profile = $fixture.matching.expectedProfiles
        $page = [pscustomobject]@{ total = 2; nextCursor = $null; items = @(
            [pscustomobject]@{ id = $earlier; profile = $profile[1] },
            [pscustomobject]@{ id = $later; profile = $profile[0] }
        ) }
        { Assert-LocalMatchingProjection -Page $page -TutorOrder @($later, $earlier) -Profiles $profile } |
            Should Not Throw
        $page.items[0].profile = [pscustomobject]@{ fullName = $profile[1].fullName; bio = 'different content' }
        { Assert-LocalMatchingProjection -Page $page -TutorOrder @($later, $earlier) -Profiles $profile } |
            Should Throw 'AI_FIXTURE_SYNTHETIC_PUBLIC_PROJECTION_REQUIRED'
    }
}
