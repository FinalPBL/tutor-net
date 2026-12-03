[CmdletBinding()]
param(
    [int]$Port = 28180,
    [int]$DbPort = 25442,
    [int]$SmtpPort = 21035,
    [string]$RuntimeEnv = 'D:\tutornet-local-secrets\r03e1-runtime.env'
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$values = @{}
foreach ($line in Get-Content -LiteralPath $RuntimeEnv) {
    if ($line -match '^([^#=]+)=(.*)$') { $values[$matches[1].Trim()] = $matches[2] }
}
foreach ($key in @('IDENTITY_PRIVATE_KEY', 'IDENTITY_PUBLIC_KEY', 'IDENTITY_KEY_ID', 'IDENTITY_MAIL_ENCRYPTION_KEY')) {
    if ([string]::IsNullOrWhiteSpace([string]$values[$key])) { throw "Missing required identity runtime value: $key" }
    [Environment]::SetEnvironmentVariable($key, $values[$key], 'Process')
}
$env:SPRING_PROFILES_ACTIVE = 'local-docs'
$env:SERVER_ADDRESS = '127.0.0.1'
$env:APP_PORT = [string]$Port
$env:DB_URL = "jdbc:postgresql://127.0.0.1:$DbPort/identity_db"
$env:DB_USERNAME = 'identity_user'
$env:DB_PASSWORD = 'identity_local_only'
$env:KAFKA_ENABLED = 'false'
$env:OUTBOX_ENABLED = 'false'
$env:REDIS_HEALTH_ENABLED = 'false'
$env:IDENTITY_AUTH_ENABLED = 'true'
$env:IDENTITY_ISSUER = "http://127.0.0.1:$Port"
$env:IDENTITY_AUDIENCE = 'tutornet-api'
$env:SMTP_HOST = '127.0.0.1'
$env:SMTP_PORT = [string]$SmtpPort
$env:SMTP_AUTH = 'false'
$env:SMTP_STARTTLS = 'false'
$env:IDENTITY_MAIL_FROM = 'identity@example.test'
$env:IDENTITY_VERIFICATION_URL = 'http://127.0.0.1:3000/verify-email'
$env:IDENTITY_RESET_URL = 'http://127.0.0.1:3000/reset-password'
$jar = (Resolve-Path (Join-Path $repo 'services/identity-service/target/identity-service-0.1.0-SNAPSHOT.jar')).Path
$log = Join-Path $PSScriptRoot 'r03-final-01-p0-role-clone-identity.log'
$err = Join-Path $PSScriptRoot 'r03-final-01-p0-role-clone-identity.err.log'
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$process = Start-Process -FilePath $java -ArgumentList @('-jar', $jar) -WorkingDirectory $repo -RedirectStandardOutput $log -RedirectStandardError $err -PassThru
Write-Output $process.Id
