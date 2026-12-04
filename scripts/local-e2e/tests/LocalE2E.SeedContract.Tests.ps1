Import-Module (Join-Path $PSScriptRoot '..\LocalE2E.psm1') -Force

Describe 'seed API contract guards' {
    It 'rejects login before local verification confirmation' {
        $threw = $false
        try { Assert-LocalSeedStepOrder @('register', 'login') } catch { $threw = $true }
        $threw | Should Be $true
        { Assert-LocalSeedStepOrder @('register', 'verification-request', 'verification-confirm', 'login') } | Should Not Throw
    }

    It 'builds merge-patch requests with the exact content type' {
        $request = New-LocalApiRequest -Method 'PATCH' -Uri 'http://127.0.0.1:48589/api/v1/profiles/me' -Token 'unit-test-token' -Body ([pscustomobject]@{ fullName = 'Local' }) -ContentType 'application/merge-patch+json'
        $request.ContentType | Should Be 'application/merge-patch+json'
        $request.Body | Should Match 'Local'
        $request.Body | Should Not Match 'unit-test-token'
    }
}
