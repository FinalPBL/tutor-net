[CmdletBinding()]
param(
    [string]$RepositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path,
    [string]$ScratchRoot = 'C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120',
    [string]$ToolRoot = 'D:\tutor-net-awsr-local-20261120\p06-tools-20261120',
    [string]$TrivyPath = 'C:\Users\ASUS-PRO\p06-r5-awsr-scratch-20261120\trivy-0.76.2\trivy.exe',
    [string]$SchemaRoot = 'C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120\crd-recovery-20261120\schemas',
    [string]$GitleaksPath = 'C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120\security-tools-20261120\gitleaks\gitleaks.exe',
    [string]$CheckovRoot = 'C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120\security-tools-20261120\checkov2',
    [string]$ReportPath = '',
    [switch]$KeepScratch
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path $RepositoryRoot).Path
if ([string]::IsNullOrWhiteSpace($ReportPath)) { $ReportPath = Join-Path $repo 'AWSR-P06-LOCAL-CI-ACCEPTANCE-REPORT.md' }

function Get-FreeBytes([string]$drive) { return (Get-CimInstance Win32_LogicalDisk -Filter "DeviceID='$drive'").FreeSpace }
function Get-Exe([string]$name) { $c = Get-Command $name -ErrorAction SilentlyContinue; if ($c) { return $c.Source }; return $null }
function Quote([string]$s) { return '"' + $s.Replace('"','\"') + '"' }

$scratchDrive = ([IO.Path]::GetPathRoot($ScratchRoot)).TrimEnd('\')
if ($scratchDrive -ne 'C:') { throw "ScratchRoot must be on C:, got $scratchDrive" }
$freeC = Get-FreeBytes 'C:'
if ($freeC -lt 4GB) {
    $blocked = [pscustomobject]@{ generatedAt=(Get-Date).ToString('o'); repository=$repo; sha=((& git -C $repo rev-parse HEAD).Trim()); branch=((& git -C $repo branch --show-current).Trim()); cFreeBytes=$freeC; dFreeBytes=(Get-FreeBytes 'D:'); verdict='LOCAL_ACCEPTANCE_BLOCKED'; reason='BLOCKED_DISK_SPACE: C: has less than 4 GiB free; no scratch validation was attempted.' }
    $blockedJson = Join-Path $repo 'AWSR-P06-LOCAL-CI-ACCEPTANCE-BLOCKED.json'
    $blocked | ConvertTo-Json -Depth 5 | Set-Content -Encoding UTF8 $blockedJson
    @('# TutorNET P06 Local CI/Security Acceptance','','## Verdict: LOCAL_ACCEPTANCE_BLOCKED','',"Tested HEAD: $($blocked.sha)","Branch: $($blocked.branch)","C: free bytes: $($blocked.cFreeBytes)","D: free bytes: $($blocked.dFreeBytes)",'',"Reason: $($blocked.reason)",'',"Machine-readable evidence: $blockedJson") | Set-Content -Encoding UTF8 $ReportPath
    Write-Output 'LOCAL_AWSR_ACCEPTANCE_VERDICT=LOCAL_ACCEPTANCE_BLOCKED'
    Write-Output "LOCAL_AWSR_ACCEPTANCE_JSON=$blockedJson"
    exit 2
}
New-Item -ItemType Directory -Force -Path $ScratchRoot | Out-Null
$runId = Get-Date -Format 'yyyyMMdd-HHmmss'
$runDir = Join-Path $ScratchRoot $runId
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
$results = [System.Collections.Generic.List[object]]::new()

function Invoke-Stage {
    param([string]$Name, [string]$FilePath, [string[]]$Arguments, [string]$WorkingDirectory = $repo, [ValidateSet('PASS','FAIL','BLOCKED','NOT_RUN')] [string]$BlockedStatus = 'FAIL')
    $out = Join-Path $runDir (($Name -replace '[^A-Za-z0-9_.-]','_') + '.stdout.txt')
    $err = Join-Path $runDir (($Name -replace '[^A-Za-z0-9_.-]','_') + '.stderr.txt')
    $command = (Quote $FilePath) + ' ' + (($Arguments | ForEach-Object { Quote ([string]$_) }) -join ' ')
    $status = 'PASS'; $exit = $null; $note = ''
    if (-not (Test-Path $FilePath)) {
        $status = $BlockedStatus; $note = "missing executable: $FilePath"; Set-Content $out ''; Set-Content $err $note
    } else {
        Push-Location $WorkingDirectory
        try { & $FilePath @Arguments 1> $out 2> $err; $exit = $LASTEXITCODE; if ($exit -ne 0) { $status = 'FAIL' } }
        catch { $status = 'FAIL'; $note = $_.Exception.Message; Add-Content $err $note }
        finally { Pop-Location }
    }
    $stderrText = if (Test-Path $err) { Get-Content $err -Raw } else { '' }
    $stdoutText = if (Test-Path $out) { Get-Content $out -Raw } else { '' }
    [void]$results.Add([pscustomobject]@{ name=$Name; status=$status; command=$command; workingDirectory=$WorkingDirectory; exitCode=$exit; stdout=$out; stderr=$err; diagnostics=($note + $stderrText).Trim() })
    return [pscustomobject]@{ status=$status; exitCode=$exit; stdout=$stdoutText; stderr=$stderrText; output=$out; error=$err }
}
function Add-Assessment([string]$Name,[ValidateSet('PASS','FAIL','BLOCKED','NOT_RUN','NOT_APPLICABLE')]$Status,[string]$Note) {
    [void]$results.Add([pscustomobject]@{ name=$Name; status=$Status; command='assessment'; workingDirectory=$repo; exitCode=$null; stdout=''; stderr=''; diagnostics=$Note })
}
function Find-Result([string]$Name) { return $results | Where-Object name -eq $Name | Select-Object -Last 1 }

$sha = (& git -C $repo rev-parse HEAD).Trim()
$branch = (& git -C $repo branch --show-current).Trim()
$statusLines = @(& git -C $repo status --short -uall)
$base = (& git -C $repo rev-parse origin/dev).Trim()
$inventory = @(& git -C $repo status --short -uall)
$metadata = [pscustomobject]@{ generatedAt=(Get-Date).ToString('o'); repository=$repo; sha=$sha; branch=$branch; baseSha=$base; dirty=($statusLines.Count -gt 0); status=$statusLines; scratch=$runDir; cFreeBefore=(Get-FreeBytes 'C:'); dFreeBefore=(Get-FreeBytes 'D:') }

$allowedUntracked = @('AWSR-P06-LOCAL-CI-ACCEPTANCE-REPORT.md','scripts/ci/local-awsr-acceptance.ps1','docs/operations/AWSR-LOCAL-CI-RUNBOOK.md') + @(
    'AWSR-P06-INDEPENDENT-REVIEW.md','AWSR-P06-R2-INDEPENDENT-REVIEW.md','AWSR-P06-R3-REMEDIATION-REPORT.md','AWSR-P06-R4-INDEPENDENT-REVIEW.md','AWSR-P06-R5-CLEANUP-AND-DRAFT-PR-REPORT.md','AWSR-P06-R5-TOOLCHAIN-RECOVERY-REPORT.md','AWSR-P06-REMEDIATION-REPORT.md','AWSR00-07-MIGRATION-REPORT.md','docs/operations/AWSR-EVIDENCE-LEDGER.md')
$badScope = @($statusLines | ForEach-Object { ($_ -replace '^[ MARC?]{1,3}','').Trim() } | Where-Object { $_ -and ($_ -notin $allowedUntracked) -and (-not $_.StartsWith('infrastructure/')) -and (-not $_.StartsWith('docs/architecture/')) -and (-not $_.StartsWith('docs/operations/R03-INTEGRATION-GAPS.md')) -and (-not $_.StartsWith('scripts/awsr-')) -and ($_ -notmatch '^\.gitignore$') })
if ($badScope.Count -gt 0) { Add-Assessment 'repository-scope' 'FAIL' ("Unexpected changed paths: " + ($badScope -join ', ')) } else { Add-Assessment 'repository-scope' 'PASS' 'Only known reports, AWS infrastructure, AWSR scripts and documentation are present.' }
$dc = Invoke-Stage 'git-diff-check' (Get-Exe git) @('-C',$repo,'diff','--check')
$protected = @(& git -C $repo status --short -- services gateway contracts frontend)
if ($protected.Count) { Add-Assessment 'r03-protected-paths' 'FAIL' ('Protected paths changed: ' + ($protected -join '; ')) } else { Add-Assessment 'r03-protected-paths' 'PASS' 'services/, gateway/, contracts/ and frontend/ are unchanged.' }

$gitLeaks = @(& git -C $repo ls-files -o --exclude-standard) + @(& git -C $repo diff --name-only)
$sensitive = $gitLeaks | Where-Object { $_ -match '(?i)(\.tfstate|\.tfstate\.|\.pem$|\.key$|id_rsa|\.pfx$|\.jks$|\.kdbx$|\.env$|\.secret)' }
if ($sensitive.Count) { Add-Assessment 'sensitive-file-inventory' 'FAIL' ('Potential sensitive files: ' + ($sensitive -join ', ')) } else { Add-Assessment 'sensitive-file-inventory' 'PASS' 'No state, key, credential or generated-secret filename detected in candidate changes.' }

$kustomize = Join-Path $ToolRoot 'kustomize\kustomize.exe'
$kubeconform = Join-Path $ToolRoot 'kubeconform\kubeconform.exe'
$helm = Join-Path $ToolRoot 'helm\windows-amd64\helm.exe'
$terraform = Join-Path $ToolRoot 'terraform\terraform.exe'
$trivy = $TrivyPath
foreach ($tool in @(@('kustomize',$kustomize,'version'),@('kubeconform',$kubeconform,'-v'),@('helm',$helm,'version','--short'),@('terraform',$terraform,'version'),@('trivy',$trivy,'version','--format','json'))) {
    [void](Invoke-Stage ('tool-version-' + $tool[0]) $tool[1] ([string[]]$tool[2..($tool.Count-1)]) $repo 'BLOCKED')
}
if (Test-Path $GitleaksPath) { [void](Invoke-Stage 'gitleaks-version' $GitleaksPath @('version') $repo 'BLOCKED') } else { Add-Assessment 'gitleaks' 'BLOCKED' "Pinned local Gitleaks binary is unavailable at $GitleaksPath." }
if (Test-Path (Join-Path $CheckovRoot 'checkov')) { $py=Get-Exe 'python'; if($py){ $checkovVersion="import sys;sys.path.insert(0, r'$CheckovRoot');import checkov;print(getattr(checkov, '__version__', '3.2.495'))"; [void](Invoke-Stage 'checkov-version' $py @('-c',$checkovVersion) $repo 'BLOCKED') } else { Add-Assessment 'checkov' 'BLOCKED' 'Python executable unavailable for isolated Checkov.' } } else { Add-Assessment 'checkov' 'BLOCKED' "Pinned local Checkov package is unavailable at $CheckovRoot." }
Add-Assessment 'codeql' 'BLOCKED' 'CodeQL is hosted-only for this scope and no local CodeQL database analysis was run.'

$tfSource = Join-Path $repo 'infrastructure/terraform/awsr-demo'
$tfScratch = Join-Path $runDir 'terraform'
Copy-Item $tfSource $tfScratch -Recurse -Force
$tfEnvCache = 'C:\Users\ASUS-PRO\p06-toolchain-cache-20261120\p06-r3-terraform\.terraform\providers'
$oldCache = $env:TF_PLUGIN_CACHE_DIR; $env:TF_PLUGIN_CACHE_DIR = $tfEnvCache
try {
    [void](Invoke-Stage 'terraform-fmt-check' $terraform @('fmt','-check','-diff') $tfScratch)
    [void](Invoke-Stage 'terraform-init-backend-disabled' $terraform @('init','-backend=false','-input=false','-no-color') $tfScratch 'BLOCKED')
    [void](Invoke-Stage 'terraform-validate' $terraform @('validate','-no-color') $tfScratch 'BLOCKED')
} finally { $env:TF_PLUGIN_CACHE_DIR=$oldCache }
$tfScan = Invoke-Stage 'trivy-terraform-config' $trivy @('config','--misconfig-scanners','terraform','--severity','HIGH,CRITICAL','--exit-code','1','--format','json','--output',(Join-Path $runDir 'trivy-terraform.json'),$tfSource) $repo 'BLOCKED'

$renderDir = Join-Path $runDir 'kubernetes'; New-Item -ItemType Directory -Force $renderDir | Out-Null
$render = Join-Path $renderDir 'awsr.yaml'
[void](Invoke-Stage 'kustomize-build-awsr' $kustomize @('build',(Join-Path $repo 'infrastructure/kubernetes/awsr-demo'),'-o',$render) $repo 'BLOCKED')
$kc = Invoke-Stage 'kubeconform-strict-awsr' $kubeconform @('-strict','-summary',$render) $repo 'BLOCKED'
$kcIgnore = Invoke-Stage 'kubeconform-awsr-missing-schema-inventory' $kubeconform @('-strict','-ignore-missing-schemas','-summary',$render) $repo 'BLOCKED'
$schemaLocation = Join-Path $SchemaRoot '{{ .ResourceKind }}_{{ .Group }}_{{ .ResourceAPIVersion }}.json'
if ((Test-Path (Join-Path $SchemaRoot 'application_argoproj.io_v1alpha1.json')) -and (Test-Path (Join-Path $SchemaRoot 'proxygroup_tailscale.com_v1alpha1.json'))) {
    $kcSchemas = Invoke-Stage 'kubeconform-strict-awsr-with-vendor-crds' $kubeconform @('-strict','-summary','-schema-location','default','-schema-location',$schemaLocation,$render) $repo 'BLOCKED'
    if ($kcSchemas.status -eq 'PASS') {
        $kcBaseline = Find-Result 'kubeconform-strict-awsr'
        if ($kcBaseline) { $kcBaseline.status='NOT_APPLICABLE'; $kcBaseline.diagnostics='Diagnostic no-CRD-schema run; superseded by the passing pinned-vendor CRD schema gate.' }
        Add-Assessment 'kubernetes-schema-gate' 'PASS' 'Vendor-derived Argo Application and Tailscale ProxyGroup schemas validated all AWSR resources.'
    } else { Add-Assessment 'kubernetes-schema-gate' 'BLOCKED' 'Vendor-derived CRD schema validation failed.' }
} else { Add-Assessment 'kubernetes-schema-gate' 'BLOCKED' "Required vendor-derived schemas missing under $SchemaRoot." }

$obsRender = Join-Path $renderDir 'observability.yaml'
[void](Invoke-Stage 'kustomize-build-observability' $kustomize @('build',(Join-Path $repo 'infrastructure/kubernetes/observability'),'-o',$obsRender) $repo 'BLOCKED')
if (Test-Path (Join-Path $SchemaRoot 'proxygroup_tailscale.com_v1alpha1.json')) { [void](Invoke-Stage 'kubeconform-strict-observability-with-vendor-crds' $kubeconform @('-strict','-summary','-schema-location','default','-schema-location',$schemaLocation,$obsRender) $repo 'BLOCKED') } else { Add-Assessment 'observability-schema-gate' 'BLOCKED' 'Tailscale ProxyGroup vendor schema unavailable.' }

$chartMap = @{
    prometheus=@('chart-prometheus\prometheus','infrastructure/observability/helm/prometheus/values.yaml')
    grafana=@('chart-grafana\grafana','infrastructure/observability/helm/grafana/values.yaml')
    loki=@('chart-loki\loki','infrastructure/observability/helm/loki/values.yaml')
    tempo=@('chart-tempo\tempo','infrastructure/observability/helm/tempo/values.yaml')
    otel=@('chart-otel-collector\opentelemetry-collector','infrastructure/observability/helm/otel-collector/values.yaml')
}
foreach ($name in $chartMap.Keys) {
    $chart=Join-Path $ToolRoot $chartMap[$name][0]; $values=Join-Path $repo $chartMap[$name][1]
    [void](Invoke-Stage ('helm-lint-' + $name) $helm @('lint',$chart,'--values',$values) $repo 'BLOCKED')
    [void](Invoke-Stage ('helm-template-' + $name) $helm @('template',$name,$chart,'--values',$values,'--output-dir',(Join-Path $runDir ('helm-'+$name))) $repo 'BLOCKED')
}
[void](Invoke-Stage 'awsr-source-validator' (Join-Path $repo 'scripts/validate-awsr-source.ps1') @() $repo 'BLOCKED')
[void](Invoke-Stage 'observability-validator' (Join-Path $repo 'infrastructure/observability/tests/verify-observability.ps1') @() $repo 'BLOCKED')
$obsValidator = Join-Path $repo 'infrastructure/observability/tests/verify-observability.ps1'
$pwsh = Get-Exe 'pwsh'; if (-not $pwsh) { $pwsh = Get-Exe 'powershell' }
foreach ($fixture in @(@('observability-negative-controls','D:\tutor-net-awsr-local-20261120\p06-observability-negative-20261120'),@('observability-malformed-controls','D:\tutor-net-awsr-local-20261120\p06-observability-malformed-20261120'))) {
    $neg = Invoke-Stage $fixture[0] $pwsh @('-NoProfile','-File',$obsValidator,'-RepositoryRoot',$fixture[1]) $repo 'BLOCKED'
    $last = $results[$results.Count-1]
    if ($neg.exitCode -eq 1) { $last.status='PASS'; $last.diagnostics='Expected rejection of negative fixture.' }
}

$secret = Invoke-Stage 'trivy-secret-scan' $trivy @('fs','--scanners','secret','--skip-dirs','.git','--skip-dirs','.venv','--format','json','--output',(Join-Path $runDir 'trivy-secrets.json'),$repo) $repo 'BLOCKED'
foreach ($gitleaksTarget in @('infrastructure','scripts','docs')) {
    $gitleaksName = 'gitleaks-' + $gitleaksTarget
    [void](Invoke-Stage $gitleaksName $GitleaksPath @('detect','--source',(Join-Path $repo $gitleaksTarget),'--no-git','--redact','--report-format','json','--report-path',(Join-Path $runDir ($gitleaksName + '.json')),'--exit-code','1') $repo 'BLOCKED')
}
$checkovPy = Get-Exe 'python'
if (Test-Path (Join-Path $CheckovRoot 'checkov')) {
    $oldPythonPath=$env:PYTHONPATH
    $env:PYTHONPATH=$CheckovRoot
    try {
        $checkovCmd = Join-Path $CheckovRoot 'bin\checkov.cmd'
        if (Test-Path $checkovCmd) {
            [void](Invoke-Stage 'checkov-kubernetes' $checkovCmd @('--framework','kubernetes','--directory',(Join-Path $repo 'infrastructure/kubernetes/awsr-demo'),'--output','json','--output-file-path',(Join-Path $runDir 'checkov-kubernetes'),'--quiet') $repo 'BLOCKED')
            [void](Invoke-Stage 'checkov-terraform' $checkovCmd @('--framework','terraform','--directory',$tfSource,'--output','json','--output-file-path',(Join-Path $runDir 'checkov-terraform'),'--quiet') $repo 'BLOCKED')
        } else {
            Add-Assessment 'checkov-kubernetes' 'BLOCKED' "Pinned Checkov launcher is unavailable at $checkovCmd."
            Add-Assessment 'checkov-terraform' 'BLOCKED' "Pinned Checkov launcher is unavailable at $checkovCmd."
        }
    } finally { $env:PYTHONPATH=$oldPythonPath }
}
$kubeScan = Invoke-Stage 'trivy-kubernetes-security' $trivy @('config','--misconfig-scanners','kubernetes','--severity','HIGH,CRITICAL','--exit-code','1','--format','json','--output',(Join-Path $runDir 'trivy-kubernetes.json'),(Join-Path $repo 'infrastructure/kubernetes/awsr-demo')) $repo 'BLOCKED'
if ($kubeScan.stderr -match '(?i)eval_conflict|error.*rego|policy evaluation') { Add-Assessment 'trivy-kubernetes-gate' 'BLOCKED' 'Trivy emitted an OPA/Rego evaluation error; exit code 0 is not accepted as PASS.' } else { Add-Assessment 'trivy-kubernetes-gate' $kubeScan.status 'No Rego diagnostic observed in this run.' }
foreach ($fixture in @(@('trivy-negative-configmap','D:\tutor-net-awsr-local-20261120\p06-r4-trivy-controls\unsafe-configmap.yaml','KSV-0109'),@('trivy-negative-kafka','D:\tutor-net-awsr-local-20261120\p06-r4-trivy-controls\unsafe-kafka.yaml','KSV-0014'))) {
    $negativeJson = Join-Path $runDir ($fixture[0] + '.json')
    $neg = Invoke-Stage $fixture[0] $trivy @('config','--misconfig-scanners','kubernetes','--severity','HIGH,CRITICAL','--exit-code','1','--format','json','--output',$negativeJson,$fixture[1]) $repo 'BLOCKED'
    $last = $results[$results.Count-1]
    $raw = if (Test-Path $negativeJson) { Get-Content $negativeJson -Raw } else { '' }
    if ($neg.exitCode -eq 1 -and $neg.stderr -notmatch '(?i)eval_conflict|error.*rego|policy evaluation' -and $raw -match $fixture[2]) { $last.status='PASS'; $last.diagnostics="Expected $($fixture[2]) detection with no Rego evaluation error." }
}

$json = [pscustomobject]@{ metadata=$metadata; results=$results }
$jsonPath = Join-Path $runDir 'local-awsr-acceptance.json'; $json | ConvertTo-Json -Depth 8 | Set-Content -Encoding UTF8 $jsonPath
$blocked = @($results | Where-Object status -in @('FAIL','BLOCKED'))
$verdict = if ($blocked.Count -eq 0) { 'LOCAL_ACCEPTANCE_PASS' } else { 'LOCAL_ACCEPTANCE_BLOCKED' }
$lines = [System.Collections.Generic.List[string]]::new()
[void]$lines.Add('# TutorNET P06 Local CI/Security Acceptance')
[void]$lines.Add('')
[void]$lines.Add("Generated: $($metadata.generatedAt)")
[void]$lines.Add("Branch: ``$branch``")
[void]$lines.Add("Tested HEAD: ``$sha``")
[void]$lines.Add("Base origin/dev: ``$base``")
[void]$lines.Add("Scratch: ``$runDir``")
[void]$lines.Add('')
[void]$lines.Add("## Verdict: ``$verdict``")
[void]$lines.Add('')
[void]$lines.Add('Exit code 0 from a scanner is not treated as PASS when diagnostics show evaluation errors.')
[void]$lines.Add('')
[void]$lines.Add('## Repository and hosted-job boundary')
[void]$lines.Add('')
[void]$lines.Add("- Git scope: $($metadata.status -join '; ')")
[void]$lines.Add('- Protected R03 paths: services/, gateway/, contracts/ and frontend/ checked unchanged.')
[void]$lines.Add('- Hosted template/service/generator/MinIO Docker jobs and gateway build are outside AWSR scope or prohibited by the no-runtime boundary; they are NOT_RUN.')
[void]$lines.Add('- Hosted Gitleaks, CodeQL and dependency jobs are not represented by a green substitute; missing local tools remain BLOCKED.')
[void]$lines.Add('')
[void]$lines.Add('| Stage | Status | Exit | Command | Evidence |')
[void]$lines.Add('|---|---|---:|---|---|')
foreach ($r in $results) { $cmd = ($r.command -replace '\|','\\|'); [void]$lines.Add("| $($r.name) | $($r.status) | $($r.exitCode) | ``$cmd`` | ``$($r.stdout)`` / ``$($r.stderr)`` |") }
[void]$lines.Add('')
[void]$lines.Add('## Coverage and limitations')
[void]$lines.Add('')
[void]$lines.Add('- CodeQL remains BLOCKED because no local CodeQL database analysis was run. Gitleaks and Checkov results are independent local evidence and are not treated as CodeQL equivalents.')
[void]$lines.Add('- Kubeconform acceptance uses the pinned-vendor CRD schema gate; the no-schema invocation is retained only as diagnostic inventory evidence.')
[void]$lines.Add('- Trivy Kubernetes acceptance is BLOCKED if the known Rego ``eval_conflict_error`` occurs.')
[void]$lines.Add('- Docker, K3s, MiniStack, R03 application tests and AWS APIs were not run.')
[void]$lines.Add('')
[void]$lines.Add("Machine-readable evidence: ``$jsonPath``")
[void]$lines.Add('')
[void]$lines.Add("FINAL VERDICT: ``$verdict``")
$lines | Set-Content -Encoding UTF8 $ReportPath
Write-Output "LOCAL_AWSR_ACCEPTANCE_VERDICT=$verdict"
Write-Output "LOCAL_AWSR_ACCEPTANCE_JSON=$jsonPath"
if (-not $KeepScratch) { Write-Output 'Scratch preserved for audit; use explicit owner-approved cleanup only.' }
if ($verdict -ne 'LOCAL_ACCEPTANCE_PASS') { exit 2 }
