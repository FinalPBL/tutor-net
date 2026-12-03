# Staging Gateway/Web access

## Current verified network facts

- EC2: `i-0f08ebc30d92bc587` (`tutornet-awsr-k3s`)
- Public IPv4: `13.237.32.207`
- Public DNS: `ec2-13-237-32-207.ap-southeast-2.compute.amazonaws.com`
- Private/K3s node address: `172.31.1.92`
- Security group: `sg-0c5c0a2cbe21ba3d7`
- TCP/443: open from `0.0.0.0/0`
- TCP/80: no explicit ingress rule observed

The repository approval packet does not contain an approved public domain,
certificate authority, or external TLS provisioning method. There is therefore
no publicly trusted HTTPS hostname to claim. Existing Traefik, Services,
namespace, and policy resources remain deployment-owner controlled.

## Staging-only IP certificate

The deployment owner may run
`infrastructure/host/network/staging-tls-bootstrap.ps1` on the staging node with
`13.237.32.207`. It creates a short-lived self-signed certificate with an IP
subject alternative name under protected runtime storage. The private key is
never committed, copied through chat, or placed in artifacts. The script is
idempotent while the existing certificate still covers the requested IP.

This certificate is not publicly trusted and is not a substitute for an
approved domain/CA decision.

## Pinned verification plan

1. The deployment owner records the SHA-256 fingerprint of the runtime
   certificate through the approved operator channel; do not paste the private
   key anywhere.
2. Configure the existing Traefik TLS secret from that protected runtime
   material only. No Kubernetes mutation is performed by this source patch.
3. Verify the exact certificate and endpoint without `curl -k` or auth bypass:

   ```powershell
   openssl s_client -connect 13.237.32.207:443 -servername 13.237.32.207 `
     -verify_return_error -CAfile staging-ip.crt < $null
   curl.exe --fail --silent --show-error --cacert staging-ip.crt `
     https://13.237.32.207/actuator/health
   ```

4. Compare the served certificate fingerprint to the operator-recorded pin and
   confirm the response is from the expected Gateway/Web route. A failure is a
   staging connectivity/configuration blocker, not evidence of public trust.

No public DNS, external CA registration, new EC2/ALB/EIP, paid DNS, KMS,
monitoring, or deployment is implied by this preparation.
