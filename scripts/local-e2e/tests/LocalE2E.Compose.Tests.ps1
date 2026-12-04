Describe 'start-local-dependencies entrypoint' {
    It 'supports a non-mutating WhatIf plan over the existing compose files' {
        $output = & (Join-Path $PSScriptRoot '..\start-local-dependencies.ps1') -WhatIf
        ($output -join "`n") | Should Match '"status":"WHATIF"'
    }
}
