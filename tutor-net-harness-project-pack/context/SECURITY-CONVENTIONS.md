# Tutor Net Backend — Security Conventions

## Authentication model

A User represents a Tutor Net identity.

An Account represents an authentication method/provider belonging to a User.

One User may own multiple Accounts.

Provider design must be extensible beyond LOCAL, GOOGLE, or GITHUB.

Do not equate OAuth email equality with permission to link accounts.

## Access token

Access tokens are short-lived JWTs.

Expected claims include:

- sub: user id
- sid: session id
- jti: unique token id
- ver: authentication version
- iat
- exp

Never persist access-token values in PostgreSQL or Redis.

Never log:

- Authorization headers
- access tokens
- refresh tokens
- passwords
- OAuth client secrets

## Refresh token

Refresh tokens are opaque secrets.

Server persistence stores only a cryptographic digest/hash, never plaintext.

Use refresh-token rotation.

Reuse of an already rotated refresh token must be detectable and should revoke
the affected token family/session according to policy.

## Logout

Current-session logout must revoke the refresh session and may blacklist the
current access-token jti until token expiry.

Expected Redis key convention:

    BLACK_LIST_{userId}_{jti}

The key TTL must not exceed the remaining access-token lifetime.

## Logout all

Do not enumerate and persist every access token.

Use an authentication-version strategy plus revocation of active refresh
sessions so pre-existing tokens can be rejected after logout-all or a
password-change-with-logout-all operation.

## RBAC

Authorization is permission-oriented.

Relationships:

    User N:M Role
    Role N:M Permission

Initial roles:

- ADMIN
- TUTOR
- LEARNER

Do not invent business permissions before corresponding use cases exist.

Avoid widespread business authorization logic such as:

    if role == ADMIN ...

Prefer capability/permission checks.

## Passwords

Use a standard adaptive password hashing algorithm through Spring Security.
Do not implement custom cryptography.

## Browser security

If refresh tokens are later carried in secure HttpOnly cookies, explicitly
design:

- Secure
- HttpOnly
- SameSite
- CSRF protection
- CORS allowlist

Do not permanently disable CSRF/CORS and call that production-ready.

## Failure behavior

Authentication errors must avoid account enumeration.

Security state failures must be considered separately from ordinary cache
failures; do not silently allow authorization because Redis is unavailable.
