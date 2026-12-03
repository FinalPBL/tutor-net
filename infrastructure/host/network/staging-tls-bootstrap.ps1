param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^(?:\d{1,3}\.){3}\d{1,3}$')]
    [string] $PublicIp,

    [string] $CertificateDirectory = "$env:ProgramData\TutorNET\staging-tls",
    [int] $ValidityDays = 30
)

$ErrorActionPreference = 'Stop'

# This script is intended to run on the staging node by the deployment owner.
# The private key never leaves this protected runtime directory and is never
# written to the repository, chat, or an artifact.
$certPath = Join-Path $CertificateDirectory 'staging-ip.crt'
$keyPath = Join-Path $CertificateDirectory 'staging-ip.key'
$configPath = Join-Path $CertificateDirectory 'openssl-san.cnf'

if (-not (Get-Command openssl.exe -ErrorAction SilentlyContinue)) {
    throw 'openssl.exe is required on the staging node; no installer or package manager is invoked.'
}

New-Item -ItemType Directory -Path $CertificateDirectory -Force | Out-Null

if ((Test-Path $certPath) -and (Test-Path $keyPath)) {
    $existing = & openssl.exe x509 -in $certPath -noout -text 2>$null | Out-String
    if ($existing -match "IP Address:$([regex]::Escape($PublicIp))" -and $existing -match 'CA:FALSE') {
        Write-Output "Existing staging certificate covers IP $PublicIp; no regeneration performed."
        exit 0
    }
}

@"
[req]
distinguished_name = req_distinguished_name
x509_extensions = v3_req
prompt = no

[req_distinguished_name]
CN = $PublicIp

[v3_req]
basicConstraints = critical,CA:FALSE
keyUsage = critical,digitalSignature,keyEncipherment
extendedKeyUsage = serverAuth
subjectAltName = IP:$PublicIp
"@ | Set-Content -LiteralPath $configPath -Encoding ascii

& openssl.exe req -x509 -newkey rsa:3072 -sha256 -days $ValidityDays -nodes `
    -keyout $keyPath -out $certPath -config $configPath -extensions v3_req
if ($LASTEXITCODE -ne 0) { throw "openssl certificate generation failed with exit code $LASTEXITCODE" }

Remove-Item -LiteralPath $configPath -Force
icacls.exe $CertificateDirectory /inheritance:r | Out-Null
icacls.exe $CertificateDirectory /grant:r 'SYSTEM:(OI)(CI)(F)' 'Administrators:(OI)(CI)(F)' | Out-Null
icacls.exe $keyPath /inheritance:r | Out-Null
icacls.exe $keyPath /grant:r 'SYSTEM:(F)' 'Administrators:(F)' | Out-Null

Write-Output "Generated staging-only self-signed certificate: $certPath"
Write-Output 'The certificate is not publicly trusted; distribute only the certificate pin through the approved runtime channel.'
