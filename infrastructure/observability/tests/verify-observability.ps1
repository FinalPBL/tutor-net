[CmdletBinding()]
param(
    [string]$RepositoryRoot = ''
)

if ([string]::IsNullOrWhiteSpace($RepositoryRoot)) {
    $RepositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
}

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Fail([string]$Message) {
    throw "OBSERVABILITY_STATIC_CHECK_FAILED: $Message"
}

function Require-File([string]$RelativePath) {
    $path = Join-Path $RepositoryRoot $RelativePath
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        Fail "missing required file: $RelativePath"
    }
    return $path
}

function Require-Text([string]$RelativePath, [string]$Pattern) {
    $path = Require-File $RelativePath
    $content = Get-Content -LiteralPath $path -Raw
    if ($content -notmatch $Pattern) {
        Fail "required pattern '$Pattern' missing from $RelativePath"
    }
    return $content
}

function Get-YamlSection([string]$Content, [string]$Name, [int]$Indentation = 0) {
    $lines = $Content -split '\r?\n'
    $heading = (' ' * $Indentation) + $Name + ':'
    $start = -1
    for ($index = 0; $index -lt $lines.Count; $index++) {
        if ($lines[$index] -ceq $heading) {
            $start = $index
            break
        }
    }
    if ($start -lt 0) { return '' }

    $end = $lines.Count
    for ($index = $start + 1; $index -lt $lines.Count; $index++) {
        if ([string]::IsNullOrWhiteSpace($lines[$index])) { continue }
        $leadingWhitespace = [regex]::Match($lines[$index], '^[ \t]*').Length
        if ($leadingWhitespace -le $Indentation) {
            $end = $index
            break
        }
    }
    return ($lines[$start..($end - 1)] -join "`n")
}

$requiredFiles = @(
    'infrastructure/kubernetes/kustomization.yaml',
    'infrastructure/kubernetes/gitops/observability/kustomization.yaml',
    'infrastructure/kubernetes/gitops/observability/README.md',
    'infrastructure/kubernetes/gitops/observability/observability-config.yaml',
    'infrastructure/kubernetes/gitops/observability/prometheus.yaml',
    'infrastructure/kubernetes/gitops/observability/grafana.yaml',
    'infrastructure/kubernetes/gitops/observability/loki.yaml',
    'infrastructure/kubernetes/gitops/observability/tempo.yaml',
    'infrastructure/kubernetes/gitops/observability/otel-collector.yaml',
    'infrastructure/kubernetes/observability/kustomization.yaml',
    'infrastructure/kubernetes/observability/collector-rbac.yaml',
    'infrastructure/kubernetes/observability/network-policies.yaml',
    'infrastructure/kubernetes/observability/grafana-tailscale.yaml',
    'infrastructure/kubernetes/observability/grafana-dashboard-overview.yaml',
    'infrastructure/kubernetes/observability/grafana-dashboard-logs.yaml',
    'infrastructure/observability/versions.lock.yaml',
    'infrastructure/observability/helm/prometheus/values.yaml',
    'infrastructure/observability/helm/grafana/values.yaml',
    'infrastructure/observability/helm/loki/values.yaml',
    'infrastructure/observability/helm/tempo/values.yaml',
    'infrastructure/observability/helm/otel-collector/values.yaml',
    'infrastructure/observability/tests/fixtures/profile-service-log.json',
    'infrastructure/observability/tests/README.md',
    'infrastructure/observability/README.md',
    'infrastructure/observability/DEPLOYMENT-RUNBOOK.md'
)

foreach ($file in $requiredFiles) { [void](Require-File $file) }

$fixturePath = Require-File 'infrastructure/observability/tests/fixtures/profile-service-log.json'
try {
    $fixture = Get-Content -LiteralPath $fixturePath -Raw | ConvertFrom-Json
} catch {
    Fail "profile-service-log.json is not valid JSON: $($_.Exception.Message)"
}
if ($fixture.service -ne 'profile-service') { Fail 'fixture service must be profile-service' }
if ($fixture.event -ne 'http.request') { Fail 'fixture event must be http.request' }
if ([string]::IsNullOrWhiteSpace($fixture.requestId)) { Fail 'fixture requestId must be present' }
foreach ($requiredField in @('timestamp', 'level', 'severity', 'correlationId', 'traceId', 'spanId')) {
    if (-not ($fixture.PSObject.Properties.Name -contains $requiredField)) {
        Fail "fixture $requiredField field must be present"
    }
}
foreach ($requiredValue in @('timestamp', 'level', 'severity', 'correlationId')) {
    if ([string]::IsNullOrWhiteSpace([string]$fixture.$requiredValue)) {
        Fail "fixture $requiredValue must be present and non-empty"
    }
}
foreach ($optionalTraceField in @('traceId', 'spanId')) {
    if ($null -ne $fixture.$optionalTraceField -and [string]::IsNullOrWhiteSpace([string]$fixture.$optionalTraceField)) {
        Fail "fixture $optionalTraceField must be null or non-empty"
    }
}

$lock = Require-Text 'infrastructure/observability/versions.lock.yaml' 'status:\s+provisional'
if ($lock -notmatch '(?m)^\s+helm_lint:\s+passed\s*$' -or
    $lock -notmatch '(?m)^\s+helm_template:\s+passed\s*$' -or
    $lock -notmatch '(?m)^runtime_validation:\s+not_verified\s*$') {
    Fail 'versions.lock.yaml must distinguish passed local Helm checks from unverified runtime state'
}
$expectedPins = @{
    'prometheus-community/prometheus' = '25.27.0'
    'grafana/grafana' = '8.5.12'
    'grafana/loki' = '6.23.0'
    'grafana/tempo' = '1.18.1'
    'open-telemetry/opentelemetry-collector' = '0.111.0'
}
foreach ($chart in $expectedPins.Keys) {
    if ($lock -notmatch [regex]::Escape($chart) -or $lock -notmatch "version:\s+$([regex]::Escape($expectedPins[$chart]))") {
        Fail "versions.lock.yaml missing expected pin $chart $($expectedPins[$chart])"
    }
}

$appPins = @(
    @{ File = 'infrastructure/kubernetes/gitops/observability/prometheus.yaml'; Pin = '25.27.0'; ReleaseName = 'tutornet-prometheus' },
    @{ File = 'infrastructure/kubernetes/gitops/observability/grafana.yaml'; Pin = '8.5.12'; ReleaseName = 'tutornet-grafana' },
    @{ File = 'infrastructure/kubernetes/gitops/observability/loki.yaml'; Pin = '6.23.0'; ReleaseName = 'tutornet-loki' },
    @{ File = 'infrastructure/kubernetes/gitops/observability/tempo.yaml'; Pin = '1.18.1'; ReleaseName = 'tutornet-tempo' },
    @{ File = 'infrastructure/kubernetes/gitops/observability/otel-collector.yaml'; Pin = '0.111.0'; ReleaseName = 'otel-collector' }
)
foreach ($app in $appPins) {
    $appText = Require-Text $app.File "targetRevision:\s+$([regex]::Escape($app.Pin))"
    if ($appText -notmatch "(?m)^\s+releaseName:\s+$([regex]::Escape($app.ReleaseName))\s*$") {
        Fail "$($app.File) missing stable Helm releaseName: $($app.ReleaseName)"
    }
}

$applicationDirectory = Join-Path $RepositoryRoot 'infrastructure/kubernetes/gitops/observability'
$applicationFiles = @(Get-ChildItem -LiteralPath $applicationDirectory -Filter '*.yaml' -File -Recurse)
$childApplications = @($applicationFiles | Where-Object {
    (Get-Content -LiteralPath $_.FullName -Raw) -match '(?m)^kind:\s+Application\s*$'
})
if ($childApplications.Count -ne 6) { Fail 'observability GitOps directory must contain exactly six child Applications' }
foreach ($application in $childApplications) {
    $applicationText = Get-Content -LiteralPath $application.FullName -Raw
    if ($applicationText -match '(?m)^\s+automated:\s*(?:\{\})?\s*$') {
        Fail "$($application.Name) must remain manual-sync"
    }
}
if ($applicationFiles | Where-Object {
    (Get-Content -LiteralPath $_.FullName -Raw) -match '(?m)^kind:\s+ApplicationSet\s*$'
}) {
    Fail 'ApplicationSet found in observability GitOps directory; it may override manual-sync safety'
}

$otel = Require-Text 'infrastructure/observability/helm/otel-collector/values.yaml' 'mode:\s+daemonset'
if ($otel -notmatch '(?m)^\s*fullnameOverride:\s+otel-collector\s*$') {
    Fail 'Collector fullnameOverride must be otel-collector'
}
if ($otel -notmatch '(?ms)^#\s*VERIFY_BEFORE_DEPLOY:[^\r\n]*\r?\n(?:^#.*\r?\n)*^fullnameOverride:\s+otel-collector\s*$') {
    Fail 'Collector fullnameOverride must retain a VERIFY_BEFORE_DEPLOY comment'
}
$loki = Require-Text 'infrastructure/observability/helm/loki/values.yaml' 'deploymentMode:\s+SingleBinary'
if ($loki -notmatch '(?m)^\s+retention_period:\s+168h\s*$') { Fail 'Loki retention target must remain 168h' }
if ($loki -notmatch '(?i)VERIFY_BEFORE_DEPLOY') { Fail 'Loki retention settings must retain VERIFY_BEFORE_DEPLOY guidance' }
if ((Get-YamlSection $loki 'serviceAccount') -notmatch '(?m)^\s+automountServiceAccountToken:\s+false\s*$') {
    Fail 'Loki ServiceAccount token automount must be disabled'
}
if ((Get-YamlSection $loki 'rbac') -notmatch '(?m)^\s+namespaced:\s+true\s*$') {
    Fail 'Loki RBAC must not be cluster-wide'
}
$lokiRuleSidecar = Get-YamlSection $loki 'rules' 2
if ($lokiRuleSidecar -notmatch '(?m)^\s+enabled:\s+false\s*$') { Fail 'Loki Kubernetes rule sidecar must be disabled' }
foreach ($probe in @('readinessProbe:', 'livenessProbe:')) {
    if ($loki -notmatch "(?m)^$([regex]::Escape($probe))[ \t]*\r?$") {
        Fail "Loki missing probe marker: $probe"
    }
}
$tempo = Require-Text 'infrastructure/observability/helm/tempo/values.yaml' 'replicas:\s+1'
if ($tempo -notmatch '(?m)^\s+block_retention:\s+72h\s*$') { Fail 'Tempo local block retention target must remain 72h' }
if ($tempo -notmatch '(?i)VERIFY_BEFORE_DEPLOY') { Fail 'Tempo retention settings must retain VERIFY_BEFORE_DEPLOY guidance' }
foreach ($probe in @('readinessProbe:', 'livenessProbe:')) {
    if ($tempo -notmatch "(?m)^\s*$([regex]::Escape($probe))[ \t]*\r?$") {
        Fail "Tempo missing probe marker: $probe"
    }
}
foreach ($probe in @('readinessProbe:', 'livenessProbe:')) {
    if ($otel -notmatch "(?m)^\s*$([regex]::Escape($probe))[ \t]*\r?$") {
        Fail "Collector missing probe marker: $probe"
    }
}
foreach ($required in @('path: /var/log/pods', 'readOnly: true', 'start_at: end', 'type: container', 'type: json_parser', 'add_metadata_from_filepath: true', 'memory_limiter', 'batch', 'retry_on_failure', 'otlp/tempo')) {
    if ($otel -notmatch [regex]::Escape($required)) { Fail "Collector missing required setting: $required" }
}
if ($otel -match '(?i)k8sattributes') { Fail 'Collector must not depend on Kubernetes API metadata enrichment' }
if ($otel -match '(?m)^\s*retry:\s*$' -or $otel -match '(?m)^\s*-\s*retry\s*$' -or $otel -match '(?m)^\s*retry\s*$') {
    Fail 'invalid generic retry processor detected'
}
if ($otel -notmatch '(?m)^\s*traces:\s*$' -or $otel -match '(?ms)^\s*traces:.*?^\s*-\s*retry\s*$') {
    Fail 'traces pipeline contains an invalid retry processor reference'
}

$manifestDirectory = Join-Path $RepositoryRoot 'infrastructure/kubernetes/observability'
$manifestFiles = @(Get-ChildItem -LiteralPath $manifestDirectory -Filter '*.yaml' -File -Recurse)
$manifestText = ($manifestFiles | ForEach-Object { Get-Content -LiteralPath $_.FullName -Raw }) -join "`n"
$allText = (($requiredFiles | ForEach-Object { Get-Content -LiteralPath (Join-Path $RepositoryRoot $_) -Raw }) -join "`n") + "`n" + $manifestText
# Secret references such as existingSecret/passwordKey are allowed; literal
# credential-like values remain rejected.
if ($allText -match '(?im)^[ \t]*(?:-[ \t]*)?(?!existingSecret[ \t]*:)(?!passwordKey[ \t]*:)(?!userKey[ \t]*:)(?!grafana-admin[ \t]*:)(?:password|secret|token|client-secret)[ \t]*:[ \t]*(?!\$\{)(?!existingSecret\b)(?!passwordKey\b)(?!userKey\b)(?!grafana-admin\b)[^\s#][^\r\n]*') {
    Fail 'credential-like plaintext value detected in observability files'
}
if ($allText -match '(?i)type:\s*(NodePort|LoadBalancer)') { Fail 'public service type detected' }
if ($allText -match '(?i)(?m)^\s*image:\s*[^\r\n]*:latest\b|(?m)^\s*tag:\s*latest\b') { Fail 'latest image tag detected' }
$ingressResources = [regex]::Matches($manifestText, '(?m)^kind:\s+Ingress\s*$')
if ($ingressResources.Count -ne 1) { Fail 'only the single approved Grafana Tailscale Ingress is allowed' }
if ($manifestText -match '(?i)tailscale\.com/funnel|tailscale\.com/expose') {
    Fail 'Tailscale Funnel or Layer 3 service exposure is not allowed'
}

$tailscaleManifest = Require-Text 'infrastructure/kubernetes/observability/grafana-tailscale.yaml' 'apiVersion:\s+tailscale.com/v1alpha1'
$proxyGroup = [regex]::Match($tailscaleManifest, '(?ms)^apiVersion:\s+tailscale\.com/v1alpha1\s*\r?\nkind:\s+ProxyGroup\b.*?(?=^---|\z)')
if (-not $proxyGroup.Success -or
    $proxyGroup.Value -notmatch '(?m)^\s{2}name:\s+tutornet-grafana-ingress\s*$' -or
    $proxyGroup.Value -notmatch '(?m)^\s{2}type:\s+ingress\s*$' -or
    $proxyGroup.Value -notmatch '(?m)^\s{2}replicas:\s+1\s*$') {
    Fail 'ProxyGroup must use tailscale.com/v1alpha1, the approved name, type ingress, and one replica'
}
$grafanaIngress = [regex]::Match($tailscaleManifest, '(?ms)^apiVersion:\s+networking\.k8s\.io/v1\s*\r?\nkind:\s+Ingress\b.*?(?=^---|\z)')
foreach ($requiredIngressPattern in @(
    '(?m)^\s{2}name:\s+tutornet-grafana\s*$',
    '(?m)^\s{2}namespace:\s+observability\s*$',
    '(?m)^\s{4}tailscale\.com/proxy-group:\s+tutornet-grafana-ingress\s*$',
    '(?m)^\s{2}ingressClassName:\s+tailscale\s*$',
    '(?ms)tls:\s*\r?\n\s+-\s+hosts:\s*\r?\n\s+-\s+grafana\s*$',
    '(?ms)backend:\s*\r?\n\s+service:\s*\r?\n\s+name:\s+tutornet-grafana\s*\r?\n\s+port:\s*\r?\n\s+number:\s+80\s*$'
)) {
    if (-not $grafanaIngress.Success -or $grafanaIngress.Value -notmatch $requiredIngressPattern) {
        Fail "Grafana Tailscale Ingress missing approved setting: $requiredIngressPattern"
    }
}

$prometheus = Require-Text 'infrastructure/observability/helm/prometheus/values.yaml' 'scrape_configs:'
$tempoValues = Get-Content -LiteralPath (Require-File 'infrastructure/observability/helm/tempo/values.yaml') -Raw
$tempoServiceAccount = Get-YamlSection $tempoValues 'serviceAccount'
if ($tempoServiceAccount -notmatch '(?m)^\s+automountServiceAccountToken:\s+false\s*$') {
    Fail 'Tempo ServiceAccount token automount must be disabled'
}
$tempoSettings = Get-YamlSection $tempoValues 'tempo'
foreach ($probeName in @('readinessProbe', 'livenessProbe')) {
    $probe = Get-YamlSection $tempoSettings $probeName 2
    if ($probe -notmatch '(?m)^\s+port:\s+3100\s*$') { Fail "Tempo $probeName must use chart HTTP port 3100" }
}
if ($tempoValues -notmatch '(?m)^\s+http_listen_port:\s+3100\s*$') {
    Fail 'Tempo HTTP listener must match the pinned chart Service port 3100'
}
$promRbac = Get-YamlSection $prometheus 'rbac'
if ($promRbac -notmatch '(?m)^\s+create:\s+false\s*$') { Fail 'Prometheus RBAC creation must be disabled' }
$promServer = Get-YamlSection $prometheus 'server'
if ($promServer -notmatch '(?m)^\s+automountServiceAccountToken:\s+false\s*$') { Fail 'Prometheus server token automount must be disabled' }
$promAlertmanagers = Get-YamlSection $promServer 'alertmanagers' 2
if ($promAlertmanagers -notmatch '(?m)^\s+-\s+static_configs:') { Fail 'Prometheus Alertmanager target must be static, not Kubernetes-discovered' }
$promServerAccount = Get-YamlSection (Get-YamlSection $prometheus 'serviceAccounts') 'server' 2
if ($promServerAccount -notmatch '(?m)^\s+automountServiceAccountToken:\s+false\s*$') { Fail 'Prometheus ServiceAccount token automount must be disabled' }
$promAlertmanager = Get-YamlSection $prometheus 'alertmanager'
if ($promAlertmanager -notmatch '(?m)^\s+automountServiceAccountToken:\s+false\s*$') { Fail 'Alertmanager token automount must be disabled' }
$promAlertmanagerPersistence = Get-YamlSection $promAlertmanager 'persistence' 2
if ($promAlertmanagerPersistence -notmatch '(?m)^\s+enabled:\s+true\s*$') { Fail 'Alertmanager persistence must remain enabled' }
if ($promAlertmanagerPersistence -notmatch '(?m)^\s+size:\s+2Gi\s*$') { Fail 'Alertmanager PVC must request 2Gi' }
foreach ($subchart in @('kube-state-metrics', 'prometheus-node-exporter', 'prometheus-pushgateway')) {
    $subchartValues = Get-YamlSection $prometheus $subchart
    if ($subchartValues -notmatch '(?m)^\s+enabled:\s+false\s*$') { Fail "unused Prometheus subchart must be disabled: $subchart" }
}
$prometheusServerFiles = Get-YamlSection $prometheus 'serverFiles'
$prometheusServerConfig = Get-YamlSection $prometheusServerFiles 'prometheus.yml' 2
$prometheusScrapes = Get-YamlSection $prometheusServerConfig 'scrape_configs' 4
if ([string]::IsNullOrWhiteSpace($prometheusScrapes)) { Fail 'Prometheus must explicitly override chart-default scrape discovery' }
if ($prometheusScrapes -match 'kubernetes_sd_configs') { Fail 'Prometheus values must not enable Kubernetes service discovery' }
if ((Get-YamlSection $prometheus 'extraScrapeConfigs') -ne '') { Fail 'Prometheus static scrape jobs must use serverFiles.prometheus.yml.scrape_configs' }
foreach ($job in @('prometheus', 'alertmanager', 'otel-collector', 'loki', 'tempo')) {
    $jobPattern = "(?ms)^[ \t]*-[ \t]+job_name:[ \t]+$([regex]::Escape($job))[ \t]*\r?\n.*?(?=^[ \t]*-[ \t]+job_name:|\z)"
    $jobMatch = [regex]::Match($prometheus, $jobPattern)
    if (-not $jobMatch.Success) { Fail "missing scrape job: $job" }
    if ($jobMatch.Value -notmatch '(?m)^\s+service:\s+\S+') { Fail "scrape job $job is missing static service label" }
    if ($jobMatch.Value -notmatch '(?m)^\s+namespace:\s+\S+') { Fail "scrape job $job is missing static namespace label" }
}
if ($prometheus -notmatch '(?m)^\s*#\s*PENDING_DISABLED_PROFILE_SCRAPE\s*:') {
    Fail 'Profile Service scrape must retain the disabled pending marker'
}
if ($prometheus -match '(?m)^\s*-\s+job_name:\s+profile-service\s*$') {
    Fail 'Profile Service scrape job must not be active'
}
if ($prometheus -notmatch '(?m)^\s*#\s*-\s+job_name:\s+profile-service\s*$') {
    Fail 'disabled Profile Service scrape target must be preserved'
}
if ($prometheus -notmatch '(?m)^\s*#\s+metrics_path:\s+/actuator/prometheus\s*$') {
    Fail 'disabled Profile Service metrics_path must be preserved'
}
if ($prometheus -notmatch '(?m)^\s*#\s+-\s+profile-service\.tutornet-staging\.svc\.cluster\.local:8080\s*$') {
    Fail 'disabled Profile Service target must be preserved'
}
if ($prometheus -match '(?i)bearer_token|basic_auth|insecure_skip_verify|tls_config') { Fail 'Profile Service scrape target contains an auth or TLS bypass' }
foreach ($requiredAlertText in @(
    'SpringMicrometerHttp5xxRateHigh',
    'http_server_requests_seconds_count',
    'status=~"5\.\."',
    'for:\s+10m',
    'OtelCollectorExporterSendFailures',
    'otelcol_exporter_send_failed_spans',
    'otelcol_exporter_send_failed_log_records',
    'for:\s+5m'
)) {
    if ($prometheus -notmatch $requiredAlertText) { Fail "Prometheus alert coverage missing: $requiredAlertText" }
}
foreach ($annotation in @('severity:', 'service:', 'component:', 'runbook_url:')) {
    if ($prometheus -notmatch [regex]::Escape($annotation)) { Fail "Prometheus alert annotation missing: $annotation" }
}

$networkPolicies = Require-Text 'infrastructure/kubernetes/observability/network-policies.yaml' 'kind:\s+NetworkPolicy'
if ($networkPolicies -notmatch '(?m)^\s*name:\s+observability-default-deny\s*$') { Fail 'observability default-deny policy is required' }
if ($networkPolicies -match '(?i)ipBlock:|0\.0\.0\.0/0') { Fail 'broad NetworkPolicy CIDR rule detected' }
if ($networkPolicies -match '(?i)profile-service|tutornet-staging') {
    Fail 'Profile Service NetworkPolicy exceptions are not authorized while its scrape is disabled'
}
if ($networkPolicies -notmatch '(?i)Service port 80 maps to the Prometheus pod port 9090') { Fail 'Prometheus Service/pod port distinction comment is missing' }
$prometheusScrapePolicy = [regex]::Match($networkPolicies, '(?ms)name:\s+prometheus-allow-scrape-targets.*?(?=^---|\z)').Value
$prometheusScrapePorts = [regex]::Matches($prometheusScrapePolicy, '(?m)^\s+port:\s+(\d+)\s*$') | ForEach-Object { $_.Groups[1].Value }
if ($prometheusScrapePorts -notcontains '9090') { Fail 'Prometheus scrape-target egress must use pod port 9090' }
$grafanaDatasourcePolicy = [regex]::Match($networkPolicies, '(?ms)name:\s+grafana-allow-datasources.*?(?=^---|\z)').Value
$grafanaDatasourcePorts = [regex]::Matches($grafanaDatasourcePolicy, '(?m)^\s+port:\s+(\d+)\s*$') | ForEach-Object { $_.Groups[1].Value }
if ($grafanaDatasourcePorts -notcontains '9090') { Fail 'Grafana datasource egress to Prometheus must use pod port 9090' }
$prometheusIngressPolicy = [regex]::Match($networkPolicies, '(?ms)name:\s+prometheus-allow-grafana-self-alertmanager.*?(?=^---|\z)').Value
$prometheusIngressPorts = [regex]::Matches($prometheusIngressPolicy, '(?m)^\s+port:\s+(\d+)\s*$') | ForEach-Object { $_.Groups[1].Value }
if ($prometheusIngressPorts -notcontains '9090') { Fail 'Prometheus ingress must use pod port 9090' }
foreach ($unchangedPort in @('9093', '8888', '3100')) {
    if ($networkPolicies -notmatch "(?m)^\s+port:\s+$unchangedPort\s*$") { Fail "expected unchanged policy port missing: $unchangedPort" }
}
$tempoPolicy = [regex]::Match($networkPolicies, '(?ms)name:\s+tempo-allow-prometheus-grafana-collector.*?(?=^---|\z)')
$tempoPolicyPorts = [regex]::Matches($tempoPolicy.Value, '(?m)^\s+port:\s+(\d+)\s*$') | ForEach-Object { $_.Groups[1].Value }
if (-not $tempoPolicy.Success -or $tempoPolicyPorts -notcontains '3100') {
    Fail 'Tempo ingress policy must allow its rendered HTTP pod port 3100'
}
if ($tempoPolicyPorts -contains '3200') { Fail 'Tempo ingress policy must not allow the mismatched HTTP port 3200' }
$tempoScrape = [regex]::Match($prometheus, '(?ms)^[ \t]*-[ \t]+job_name:[ \t]+tempo[ \t]*\r?\n.*?(?=^[ \t]*-[ \t]+job_name:|\z)')
if (-not $tempoScrape.Success -or $tempoScrape.Value -notmatch 'tutornet-tempo\.observability\.svc\.cluster\.local:3100') {
    Fail 'Tempo scrape target must use the rendered Service port 3100'
}
$grafanaValues = Require-Text 'infrastructure/observability/helm/grafana/values.yaml' 'datasources:'
if ($grafanaValues -notmatch 'http://tutornet-tempo\.observability\.svc\.cluster\.local:3100') {
    Fail 'Grafana Tempo datasource must use the rendered Service port 3100'
}
$grafanaProxyPolicy = [regex]::Match($networkPolicies, '(?ms)name:\s+grafana-allow-tailscale-proxygroup.*?(?=^---|\z)')
foreach ($requiredProxyPolicyPattern in @(
    'kubernetes\.io/metadata\.name:\s+tailscale',
    'tailscale\.com/managed:\s+"true"',
    'tailscale\.com/parent-resource-type:\s+proxygroup',
    'tailscale\.com/parent-resource:\s+tutornet-grafana-ingress',
    'port:\s+3000'
)) {
    if (-not $grafanaProxyPolicy.Success -or $grafanaProxyPolicy.Value -notmatch $requiredProxyPolicyPattern) {
        Fail "Grafana ingress NetworkPolicy missing approved ProxyGroup selector: $requiredProxyPolicyPattern"
    }
}
$otelValues = Require-Text 'infrastructure/observability/helm/otel-collector/values.yaml' 'add_metadata_from_filepath: true'
$collectorPorts = Get-YamlSection $otelValues 'ports'
foreach ($requiredCollectorPort in @('otlp', 'otlp-http', 'metrics')) {
    $portConfig = Get-YamlSection $collectorPorts $requiredCollectorPort 2
    if ($portConfig -notmatch '(?m)^\s+hostPort:\s+0\s*$') { Fail "Collector $requiredCollectorPort hostPort must be disabled" }
}
foreach ($disabledCollectorPort in @('jaeger-compact', 'jaeger-thrift', 'jaeger-grpc', 'zipkin')) {
    $portConfig = Get-YamlSection $collectorPorts $disabledCollectorPort 2
    if ($portConfig -notmatch '(?m)^\s+enabled:\s+false\s*$') { Fail "unused Collector port must be disabled: $disabledCollectorPort" }
}
if ((Get-YamlSection $otelValues 'service') -notmatch '(?m)^\s+enabled:\s+true\s*$') {
    Fail 'Collector metrics Service must be enabled for the Prometheus scrape target'
}
$grafana = Require-Text 'infrastructure/observability/helm/grafana/values.yaml' 'datasources:'
if ($otelValues -match '(?i)k8sattributes') { Fail 'Collector must not require a Kubernetes API path' }
foreach ($requiredGrafanaValue in @(
    '(?m)^\s*rbac:\s*\r?\n\s+create:\s+false\s*$',
    '(?m)^\s*automountServiceAccountToken:\s+false\s*$',
    '(?ms)dashboardProviders:.*?path:\s+/var/lib/grafana/dashboards/overview.*?path:\s+/var/lib/grafana/dashboards/logs',
    '(?ms)extraConfigmapMounts:.*?configMap:\s+tutornet-grafana-dashboard-overview.*?configMap:\s+tutornet-grafana-dashboard-logs',
    '(?ms)sidecar:\s*\r?\n\s+dashboards:\s*\r?\n\s+enabled:\s+false'
)) {
    if ($grafana -notmatch $requiredGrafanaValue) { Fail "Grafana file-provisioning or API-isolation setting missing: $requiredGrafanaValue" }
}
foreach ($uid in @('tutornet-prometheus', 'tutornet-loki', 'tutornet-tempo')) {
    if ($grafana -notmatch "uid:\s+$([regex]::Escape($uid))") { Fail "Grafana datasource UID missing: $uid" }
}
if ($grafana -notmatch '(?s)derivedFields:.*matcherRegex:.*traceId.*\{32\}.*datasourceUid:\s+tutornet-tempo') {
    Fail 'Grafana Loki derived traceId field or Tempo link is missing'
}
foreach ($requiredTraceLink in @('tracesToLogs:', 'filterByTraceID:\s+true', 'filterBySpanID:\s+true', 'service\.name', 'service\.namespace')) {
    if ($grafana -notmatch $requiredTraceLink) { Fail "Grafana Tempo trace-to-log coverage missing: $requiredTraceLink" }
}

$readme = Require-Text 'infrastructure/observability/README.md' 'STATIC / NOT DEPLOYED'
foreach ($requiredReadmeText in @(
    'Service port 80',
    'port 9090',
    'PENDING_DISABLED_PROFILE_SCRAPE',
    'VM2',
    '54Gi',
    '75Gi',
    'manual-sync',
    'live ingestion claim'
)) {
    if ($readme -notmatch "(?i)$([regex]::Escape($requiredReadmeText))") { Fail "README missing required boundary or pending text: $requiredReadmeText" }
}
$runbook = Require-Text 'infrastructure/observability/DEPLOYMENT-RUNBOOK.md' '54Gi'
if ($runbook -notmatch '(?i)75Gi') { Fail 'runbook must retain the updated VM2 free-disk target' }
foreach ($dashboard in @('infrastructure/kubernetes/observability/grafana-dashboard-overview.yaml', 'infrastructure/kubernetes/observability/grafana-dashboard-logs.yaml')) {
    $yaml = Require-Text $dashboard 'grafana_dashboard:\s+"1"'
    if ($yaml -notmatch 'namespace:\s+observability') { Fail "$dashboard is not namespaced observability" }
    # Dashboard data keys are top-level ConfigMap data entries: exactly two spaces.
    # Keep this shape narrow; do not accept arbitrary indentation.
    $jsonMarker = [regex]::Match($yaml, '(?m)^\s{2}[A-Za-z0-9_.-]+\.json: \|\s*$')
    if (-not $jsonMarker.Success) { Fail "no dashboard JSON block found in $dashboard" }
    $jsonStart = $jsonMarker.Index + $jsonMarker.Length
    $json = $yaml.Substring($jsonStart)
    $json = [regex]::Replace($json, '(?m)^\s{4}', '')
    $json = [regex]::Replace($json, '(?m)\s+$', '')
    $json = $json.Trim()
    try {
        $dashboardObject = $json | ConvertFrom-Json
    } catch { Fail "$dashboard contains invalid dashboard JSON: $($_.Exception.Message)" }
    if ($dashboard -like '*overview.yaml') {
        foreach ($panelTitle in @('Target availability', 'HTTP request rate', 'HTTP 5xx error rate', 'HTTP p95 latency', 'JVM heap used / max', 'Process CPU', 'Collector exporter send failures')) {
            if (-not ($dashboardObject.panels.title -match [regex]::Escape($panelTitle))) { Fail "overview dashboard missing panel coverage: $panelTitle" }
        }
        $overviewText = ($dashboardObject.panels | ForEach-Object { if ($_.options.PSObject.Properties.Name -contains 'content') { $_.options.content } }) -join "`n"
        if ($overviewText -notmatch 'Kafka and storage pressure panels are pending exporter/node-metric evidence') { Fail 'overview dashboard missing pending Kafka/storage evidence note' }
    }
    if ($dashboard -like '*logs.yaml') {
        if (-not ($dashboardObject.panels.title -match 'label mapping pending')) { Fail 'logs dashboard must identify pending Loki label mapping' }
        $logsText = ($dashboardObject.panels | ForEach-Object { if ($_.options.PSObject.Properties.Name -contains 'content') { $_.options.content } }) -join "`n"
        if ($logsText -notmatch 'CAP-18 client logs are log records, not distributed traces') { Fail 'logs dashboard must distinguish CAP-18 logs from distributed traces' }
    }
}

# -----------------------------------------------------------------------
# Additional hardened text-shape checks.
# IMPORTANT: These are regex/text-shape checks of YAML source files only.
# They are NOT Kubernetes API validation, Helm schema validation, or
# kustomize rendering. Full schema/render validation is a separate gate.
# -----------------------------------------------------------------------

# 1. Grafana-to-Tempo egress in grafana-allow-datasources must use the
#    correct nested podSelector.matchLabels form, not bare key/value.
$grafanaDatasourceSection = [regex]::Match($networkPolicies, '(?ms)name:\s+grafana-allow-datasources.*?(?=^---|\z)').Value
if ($grafanaDatasourceSection -notmatch '(?ms)podSelector:\s*\r?\n\s+matchLabels:\s*\r?\n\s+app\.kubernetes\.io/name:\s+tempo') {
    Fail 'grafana-allow-datasources Tempo egress must use podSelector.matchLabels nested form, not bare key'
}

# 2. Collector Helm values must declare serviceAccount with create: false
#    and the correct shared ServiceAccount name.
if ($otelValues -notmatch '(?m)^\s*serviceAccount:\s*$') { Fail 'Collector values missing serviceAccount: block' }
if ($otelValues -notmatch '(?m)^\s*create:\s*false\s*$') { Fail 'Collector values must have create: false for serviceAccount' }
if ($otelValues -notmatch '(?m)^\s*name:\s+tutornet-otel-collector\s*$') { Fail 'Collector values must name the shared SA tutornet-otel-collector' }

# 3. Collector manifest must provide only its token-disabled ServiceAccount,
#    with no Kubernetes API permissions.
$rbacPath = Require-File 'infrastructure/kubernetes/observability/collector-rbac.yaml'
$rbac = Get-Content -LiteralPath $rbacPath -Raw
if ($rbac -notmatch '(?m)^\s*kind:\s+ServiceAccount\s*$') { Fail 'collector-rbac.yaml must contain a ServiceAccount resource' }
if ($rbac -notmatch '(?m)^\s*name:\s+tutornet-otel-collector\s*$') { Fail 'collector-rbac.yaml ServiceAccount must be named tutornet-otel-collector' }
if ($rbac -notmatch '(?m)^\s*namespace:\s+observability\s*$') { Fail 'collector-rbac.yaml ServiceAccount must be in namespace observability' }
if ($rbac -notmatch '(?m)^\s*automountServiceAccountToken:\s+false\s*$') {
    Fail 'Collector ServiceAccount token automount must be disabled'
}
if ($rbac -match '(?m)^\s*kind:\s+(ClusterRole|ClusterRoleBinding)\s*$') {
    Fail 'Collector must not have a ClusterRole or ClusterRoleBinding'
}

Write-Output 'STATIC_ONLY: observability checks passed, including manual child sync and the exact private Tailscale Ingress; no live-cluster proof was performed.'
