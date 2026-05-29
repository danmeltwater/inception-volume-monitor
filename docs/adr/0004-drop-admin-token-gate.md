# 0004 — Drop the INCEPTION_ADMIN_TOKEN gate

- **Status:** Accepted (supersedes the implicit "two-credential" design)
- **Date:** 2026-05

## Context

The service previously required two secrets to operate fully:

1. `MELTWATER_API_KEY` — upstream credential.
2. `INCEPTION_ADMIN_TOKEN` — used as an `X-Admin-Token` header gate on the
   admin endpoint.

In practice the admin token added friction without adding meaningful security:

- It was distributed alongside the Meltwater key on the same trust boundary
  (same `.env` file, same K8s `Secret`).
- Compromise of either secret implied compromise of both in any realistic
  threat model.
- It confused operators ("which token do I paste?") and led to support load.
- The UI had to thread the token through every admin request, including the
  bootstrap path where the admin was *setting* the Meltwater key.

## Decision

- Remove `INCEPTION_ADMIN_TOKEN` entirely. Drop the
  `inception.admin.token` property, the request filter, the `X-Admin-Token`
  header check, and all UI plumbing.
- `MELTWATER_API_KEY` becomes the sole secret the service consumes.
- The admin endpoint `/api/v1/admin/meltwater-key` is **unauthenticated** at
  the application layer.
- Production deployments are expected to protect the admin endpoint at the
  network layer (private network, VPN, IAP, mTLS, or an authenticating reverse
  proxy). Documented in the controller JavaDoc, the admin UI banner, and the
  root README.

## Consequences

- **Pros:**
  - One secret to rotate, audit, and inject.
  - Onboarding and "I just want to paste the key" flow is one click.
  - Tests are simpler — no token plumbing.
- **Cons / risks:**
  - The admin endpoint is now only as protected as the network in front of it.
    Anyone with HTTP reach to the pod can rotate the Meltwater key.
  - Mitigation in code: defence-in-depth via placeholder blacklist (see
    ADR 0005) means a hostile or accidental write that uses a recognisable
    placeholder is still treated as "not configured" and stops upstream
    traffic.
  - Mitigation in deployment: do not expose port 18080 publicly. Bind admin
    behind an auth proxy if the LAN is not trusted.
- This decision can be reversed by writing a new ADR that re-introduces an
  authenticator (Keycloak is already available at `infra-keycloak-1`).
