# 0005 — Admin-managed Meltwater API key + placeholder blacklist

- **Status:** Accepted
- **Date:** 2026-05

## Context

Operators need to rotate the Meltwater API key without redeploying the jar or
editing K8s `Secret`s. They also need a safe local-dev experience where the
service starts cleanly even when no real key is available — without silently
hammering the upstream API with a junk value.

## Decision

- Introduce `MeltwaterApiKeyResolver`, a single source of truth that resolves
  the effective key in this order:
  1. DB override (`app_setting.key = 'meltwater.apiKey'`,
     migration `V4__app_setting.sql`), if present and non-placeholder.
  2. `MELTWATER_API_KEY` environment variable, if present and non-placeholder.
  3. Otherwise: `isConfigured() = false`.
- Resolver state lives in an `AtomicReference<Override>` populated at
  `@PostConstruct` and updated whenever the admin endpoint writes.
- Expose three endpoints under `/api/v1/admin/meltwater-key`:
  - `GET` — `{configured, source, preview, updatedAt}` (preview is masked).
  - `PUT  { "apiKey": "…" }` — sets the DB override.
  - `DELETE` — clears the DB override (reverts to env).
- **Placeholder blacklist:** `MeltwaterProperties.keyIsConfigured(String)`
  rejects (case-insensitive prefix) `dummy`, `your-`, `placeholder`, `<`,
  `todo`, `changeme`, `fake`, `test-`. Both env and DB override values are run
  through the blacklist.
- **Defence in depth — three skip layers:**
  1. `HourlyCollectorJob` checks `keyResolver.isConfigured()` and logs
     `Hourly collection SKIPPED — MELTWATER_API_KEY not configured.`
  2. `BackfillScheduler` checks the same and logs the SKIPPED message,
     explicitly noting cursors are not advanced.
  3. `MeltwaterSearchClient` refuses to issue HTTP requests at construction
     time when unconfigured, and prints a startup banner pointing operators
     to the admin UI.

## Consequences

- Local dev is safe by default: ship a placeholder, start the jar, schedulers
  log SKIPPED, zero upstream traffic.
- Key rotation is a one-call HTTP `PUT` from the admin UI (or curl). No
  restart, no redeploy.
- The DB stores the key in plaintext (`app_setting.value`). For production,
  document that the DB should be encrypted at rest and that an external secret
  manager fronting this endpoint is the long-term answer. Captured as a
  caveat in the controller JavaDoc and the admin UI copy.
- Three skip layers feels redundant but is intentional: if any single layer is
  refactored away by mistake, the others still prevent a runaway against a
  bad key. Removing any of them requires updating this ADR.
