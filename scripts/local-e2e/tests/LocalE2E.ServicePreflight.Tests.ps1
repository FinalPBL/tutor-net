Describe 'source-backed service preflight' {
    It 'reports Skill, Marketplace, and Subscription as blocked without isolated DB overrides' {
        $output = & (Join-Path $PSScriptRoot '..\validate-local-service-preflight.ps1')
        $result = $output | ConvertFrom-Json
        $result.overall | Should Be 'BLOCKED'
        @($result.services).Count | Should Be 3
        (@($result.services | Where-Object { $_.started -eq $false }).Count) | Should Be 3
    }

    It 'rejects a cloud database override' {
        $old = $env:TUTORNET_LOCAL_MARKETPLACE_DB_URL
        try {
            $env:TUTORNET_LOCAL_MARKETPLACE_DB_URL = 'jdbc:postgresql://aws.example/service_db'
            $threw = $false
            try { & (Join-Path $PSScriptRoot '..\validate-local-service-preflight.ps1') | Out-Null } catch { $threw = $true }
            $threw | Should Be $true
        } finally {
            if ($null -eq $old) { Remove-Item Env:TUTORNET_LOCAL_MARKETPLACE_DB_URL -ErrorAction SilentlyContinue } else { $env:TUTORNET_LOCAL_MARKETPLACE_DB_URL = $old }
        }
    }
}
