$runner = Join-Path $PSScriptRoot '../run-ai-matching-local.ps1'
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
}
