[CmdletBinding()]
param(
    [string]$Project = 'tutornet-r03-final-01-p0-role-clone-20261123',
    [string]$Compose = 'integration-tests/pre-release/compose.fullstack.yaml',
    [string]$Override = 'docs/evidence/pre-release-backend-api-coverage-final/r03-final-01-p0-role-clone-compose.override.yaml',
    [string]$Identity = 'http://127.0.0.1:28180',
    [string]$Mailpit = 'http://127.0.0.1:28035',
    [string]$EvidencePath = 'docs/evidence/pre-release-backend-api-coverage-final/r03-final-01-p0-role-clone-receipt-v1.json'
)
$ErrorActionPreference = 'Stop'
$env:R03E_RUNTIME_ID = $Project
$root = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$rows = [System.Collections.Generic.List[object]]::new()
$admin = $null
$target = $null
$role = 'R03_CLONE_ROLE_' + [guid]::NewGuid().ToString('N').Substring(0, 8).ToUpperInvariant()
$permission = 'identity.r03.clone.' + [guid]::NewGuid().ToString('N').Substring(0, 8)

function Request([string]$Method, [string]$Uri, [object]$Body = $null, [hashtable]$Headers = @{}) {
    try {
        $json = $null
        if ($null -ne $Body) { $json = $Body | ConvertTo-Json -Compress -Depth 8 }
        $response = Invoke-WebRequest -UseBasicParsing -SkipHttpErrorCheck -Method $Method -Uri $Uri -Headers $Headers -Body $json -ContentType 'application/json' -TimeoutSec 20
        [pscustomobject]@{ status = [int]$response.StatusCode; body = [string]$response.Content }
    } catch {
        [pscustomobject]@{ status = 0; body = $_.Exception.Message }
    }
}

function Db([string]$Sql) {
    $output = & docker compose -f $Compose -f $Override -p $Project exec -T identity-postgres psql -U identity_user -d identity_db -At -v ON_ERROR_STOP=1 -c $Sql 2>&1
    if ($LASTEXITCODE -ne 0) { throw (($output | ForEach-Object { [string]$_ }) -join ' ') }
    (($output | ForEach-Object { [string]$_ }) -join "`n").Trim()
}

function MailToken([string]$Email) {
    for ($i = 0; $i -lt 30; $i++) {
        $messages = Invoke-RestMethod "$Mailpit/api/v1/messages"
        $message = @($messages.messages | Where-Object { [string]$_.To[0].Address -eq $Email } | Select-Object -First 1)
        if ($message.Count -gt 0) {
            $detail = Invoke-RestMethod "$Mailpit/api/v1/message/$($message[0].ID)"
            $match = [regex]::Match([string]$detail.Text, 'token=([^&\s]+)')
            if ($match.Success) { return $match.Groups[1].Value }
        }
        Start-Sleep -Seconds 1
    }
    throw 'synthetic verification token was not available in isolated Mailpit'
}

function NewVerified([string]$Prefix) {
    $email = "r03-p0-$Prefix-$([guid]::NewGuid().ToString('N'))@example.test"
    $password = 'R03-P0-isolated-2026!'
    $registered = Request 'POST' "$Identity/api/v1/auth/register" @{ email = $email; password = $password }
    if ($registered.status -ne 201) { throw "register-$Prefix=$($registered.status)" }
    $userId = ($registered.body | ConvertFrom-Json).userId
    $verified = Request 'POST' "$Identity/api/v1/auth/verification/confirm" @{ token = (MailToken $email) }
    if ($verified.status -ne 204) { throw "verify-$Prefix=$($verified.status)" }
    [pscustomobject]@{ id = [string]$userId; email = $email; password = $password }
}

function Login($User) {
    $response = Request 'POST' "$Identity/api/v1/auth/login" @{ email = $User.email; password = $User.password }
    if ($response.status -ne 200) { throw "login=$($response.status)" }
    [string](($response.body | ConvertFrom-Json).accessToken)
}

function AddRow([string]$OperationId, [string]$Method, [string]$Path, [int]$Expected, $Response, [string]$Result, [string]$Assertion) {
    $rows.Add([pscustomobject]@{
            operation_id = $OperationId
            method = $Method
            path = $Path
            expected_status = $Expected
            actual_status = $Response.status
            result = $Result
            assertion = $Assertion
            response_body_recorded = $false
            source_head = (& git -C $root rev-parse HEAD).Trim()
        })
}

try {
    $admin = NewVerified 'admin'
    $target = NewVerified 'target'
    $adminCount = [int](Db "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN';")
    if ($adminCount -ne 0) { throw "isolated ADMIN precondition failed: $adminCount" }

    $bootstrap = Get-Content -LiteralPath (Join-Path $root 'services/identity-service/scripts/bootstrap-admin.sql') -Raw
    $bootstrapOutput = $bootstrap | & docker compose -f $Compose -f $Override -p $Project exec -T identity-postgres psql -U identity_user -d identity_db -v "user_id=$($admin.id)" -f - 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'isolated ADMIN bootstrap failed' }

    $roleInsert = "INSERT INTO roles(id,code,name,description,created_at,updated_at) VALUES(gen_random_uuid(),'$role','R03 isolated role','R03 P0 disposable role',now(),now());"
    $permissionInsert = "INSERT INTO permissions(id,code,resource,action,description,created_at,updated_at) VALUES(gen_random_uuid(),'$permission','identity.r03.clone','permission','R03 P0 disposable permission',now(),now());"
    Db "$roleInsert $permissionInsert" | Out-Null
    $before = [int](Db "SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id=rp.role_id JOIN permissions p ON p.id=rp.permission_id WHERE r.code='$role' AND p.code='$permission';")
    if ($before -ne 0) { throw "isolated role-permission precondition failed: $before" }

    $adminToken = Login $admin
    $targetToken = Login $target
    $adminHeaders = @{ Authorization = "Bearer $adminToken" }
    $targetHeaders = @{ Authorization = "Bearer $targetToken" }

    $missing = Request 'GET' "$Identity/api/v1/admin/roles/$role/permissions"
    AddRow 'identity-service-get-api-v1-admin-roles-rolecode-permissions-no-token' 'GET' '/api/v1/admin/roles/{roleCode}/permissions' 401 $missing $(if ($missing.status -eq 401) { 'PASS' } else { 'FAIL' }) 'Missing bearer token is rejected before the mutation fixture.'
    $nonAdmin = Request 'GET' "$Identity/api/v1/admin/roles/$role/permissions" $null $targetHeaders
    AddRow 'identity-service-get-api-v1-admin-roles-rolecode-permissions-non-admin' 'GET' '/api/v1/admin/roles/{roleCode}/permissions' 403 $nonAdmin $(if ($nonAdmin.status -eq 403) { 'PASS' } else { 'FAIL' }) 'Verified non-ADMIN actor is forbidden in the isolated fixture.'

    $grantPath = "/api/v1/admin/roles/$role/permissions/$permission"
    $grant = Request 'PUT' "$Identity$grantPath" @{ reason = 'R03-FINAL-01 isolated P0 grant' } $adminHeaders
    $grantCount = [int](Db "SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id=rp.role_id JOIN permissions p ON p.id=rp.permission_id WHERE r.code='$role' AND p.code='$permission';")
    $grantAudit = [int](Db "SELECT count(*) FROM identity_security_audit WHERE actor_user_id='$($admin.id)' AND action='PERMISSION_GRANTED:${role}:$permission';")
    AddRow 'identity-service-put-api-v1-admin-roles-rolecode-permissions-permissioncode' 'PUT' '/api/v1/admin/roles/{roleCode}/permissions/{permissionCode}' 204 $grant $(if ($grant.status -eq 204 -and $grantCount -eq 1 -and $grantAudit -eq 1) { 'PASS' } else { 'FAIL' }) "HTTP 204; role_permission_count=$grantCount; grant_audit_count=$grantAudit"

    $revoke = Request 'DELETE' "$Identity$grantPath" @{ reason = 'R03-FINAL-01 isolated P0 revoke' } $adminHeaders
    $revokeCount = [int](Db "SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id=rp.role_id JOIN permissions p ON p.id=rp.permission_id WHERE r.code='$role' AND p.code='$permission';")
    $revokeAudit = [int](Db "SELECT count(*) FROM identity_security_audit WHERE actor_user_id='$($admin.id)' AND action='PERMISSION_REVOKED:${role}:$permission';")
    AddRow 'identity-service-delete-api-v1-admin-roles-rolecode-permissions-permissioncode' 'DELETE' '/api/v1/admin/roles/{roleCode}/permissions/{permissionCode}' 204 $revoke $(if ($revoke.status -eq 204 -and $revokeCount -eq 0 -and $revokeAudit -eq 1) { 'PASS' } else { 'FAIL' }) "HTTP 204; role_permission_count=$revokeCount; revoke_audit_count=$revokeAudit"
} finally {
    if ($admin -or $target) {
        $userIds = @($admin, $target) | Where-Object { $null -ne $_ } | ForEach-Object { "'$($_.id)'" }
        $in = $userIds -join ','
        Db "DELETE FROM identity_action_tokens WHERE user_id IN ($in); DELETE FROM identity_email_changes WHERE user_id IN ($in); DELETE FROM identity_security_audit WHERE actor_user_id IN ($in) OR target_user_id IN ($in); DELETE FROM identity_refresh_tokens WHERE user_id IN ($in); DELETE FROM user_roles WHERE user_id IN ($in); DELETE FROM account_identifiers WHERE account_id IN (SELECT id FROM accounts WHERE user_id IN ($in)); DELETE FROM password_credentials WHERE account_id IN (SELECT id FROM accounts WHERE user_id IN ($in)); DELETE FROM accounts WHERE user_id IN ($in); DELETE FROM users WHERE id IN ($in); DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code='$role') OR permission_id=(SELECT id FROM permissions WHERE code='$permission'); DELETE FROM roles WHERE code='$role'; DELETE FROM permissions WHERE code='$permission';" | Out-Null
    }
    $remainingAdmin = [int](Db "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN';")
    $result = [ordered]@{ fixture = 'tutornet-r03-final-01-p0-role-clone-20261123'; role = $role; permission = $permission; rows = $rows; cleanup = [ordered]@{ synthetic_users_removed = $true; synthetic_role_removed = $true; synthetic_permission_removed = $true; remaining_admin_assignments = $remainingAdmin }; secrets_emitted = $false }
    $result | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $root $EvidencePath) -Encoding utf8
    $result | ConvertTo-Json -Depth 8
}
