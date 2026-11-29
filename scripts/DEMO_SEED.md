# AWS demo seed runner

`seed-demo-data.ps1` is an API-only, resumable seed process. It never writes a
database directly and never stores access tokens, refresh tokens, passwords or
verification tokens in the state file. The state file contains only resource IDs,
ownership and completed registration/verification markers.

The seed input is owner-supplied JSON and must contain `accounts`; optional
`opportunities`, `posts`, `comments` and `offers` entries use the exact request
bodies accepted by the active service controllers. Each resource has a stable
`key`, so a rerun resumes from the saved ID and first reads the existing resource.
The state file is ignored by Git.

Passwords and mailbox verification tokens are supplied at runtime as:

```text
TUTORNET_DEMO_<ACCOUNT_NAME>_PASSWORD
TUTORNET_DEMO_<ACCOUNT_NAME>_VERIFICATION_TOKEN
```

where non-alphanumeric characters in the account name become `_` and the name is
upper-cased. The input JSON must not contain credential fields.

Dry-run the approved seed input first:

```powershell
./scripts/seed-demo-data.ps1 -GatewayUrl https://<aws-demo-host> -SeedFile ./scripts/demo-seed-input.json
```

Execute only after AWS authorization, HTTPS endpoint validation, secrets
provisioning and mailbox access are approved:

```powershell
./scripts/seed-demo-data.ps1 -GatewayUrl https://<aws-demo-host> -SeedFile ./scripts/demo-seed-input.json -Execute
```

The script deliberately does not invent seed accounts, IDs, verification tokens,
roles or service responses. A 403 from Marketplace or Profile is reported as an
authorization/role-provisioning defect for repair, not recorded as success.
