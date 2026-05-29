# AI Usage Report — `inception-volume-monitor` (backend)

This document records how AI tooling was used to build and evolve this service.
It exists so that reviewers, auditors, and future maintainers can reason about
provenance and verification posture without spelunking through git history.

A companion report covering the web frontend lives at
`../inception-volume-monitor-web/AI_USAGE.md`.

## Tooling

- **GitHub Copilot CLI**, powered by Claude (Anthropic) — used in plan-mode
  + autopilot. The CLI runs locally; it has shell, file, and network access
  scoped to the dev machine.
- **No other LLM service** was given source code or runtime data from this
  repo.
- No customer data, no Meltwater API responses, and no production credentials
  were ever sent to the model. Local fixtures only.

## How AI is used

- Drafting code, tests, migrations, and documentation.
- Refactoring across multiple modules in a single pass.
- Investigating logs and reproducing local issues.
- Writing ADRs (this folder structure was AI-drafted; the decisions captured
  here were human-driven).

## How AI is *not* used

- No automated commits or pushes — all changes are reviewed by the human
  operator before `git commit`.
- No production deploys. The `scripts/run-with-key.sh` and `mvn package`
  commands are only invoked locally.
- No secret rotation. The Meltwater API key is supplied by the human via the
  admin UI or env; the model never sees it (the resolver only ever exposes a
  masked preview).
- No customer support or data handling.

## Verification posture

- Every AI-authored change runs through the existing quality gates:
  - `mvn -B verify` (compile + unit + integration tests via Testcontainers).
  - For module-targeted work: `mvn -pl <module> -am test`.
  - For web work: `npm test -- --run` and `npm run lint`.
- Manual smoke after each feature: rebuild jar, restart on `:18080`, exercise
  the changed endpoints via curl, open the web on `:5173`.
- ADRs are written *after* the decision is implemented and verified — they
  capture rationale, not speculation.

## Feature log

Each entry: **Prompt → AI scope → Human review → Tests → Caveats.**

### 1. Top-Drops includes brand-new providers

- **Prompt summary:** new providers added through the UI never appeared in the
  Top-Drops table; ensure every active tuple renders even with no prior
  bucket.
- **AI scope:** `DashboardService` / `VolumeQueryService` SQL switched from
  `INNER JOIN` + `HAVING prev > 0` to `LEFT JOIN` + `COALESCE`; DTO field
  `dropPct` made nullable; controller test added asserting `prev = 0`,
  `dropPct = null` for a tuple with only a current bucket.
- **Human review:** confirmed query plan still uses the index; verified the
  ordering on the frontend pushes nulls last.
- **Tests:** new controller-level test in `monitor-api`.
- **Caveats:** API behaviour change — `dropPct` is now nullable. Documented in
  [ADR 0002](docs/adr/0002-top-drops-includes-new-providers.md).

### 2. 90-day self-healing backfill cron

- **Prompt summary:** cron that backfills 90 days per `(provider, source,
  mediaType)`, doesn't re-fetch, respects rate limits, runs hourly at `:15`.
- **AI scope:** `BackfillScheduler` + `BackfillCursor` entity/repository +
  `V3__backfill_cursor.sql` migration; new `GET /api/v1/backfill/cursors`
  endpoint; integration test covering cursor advance + skip-on-unconfigured.
- **Human review:** verified `maxHoursPerTick=60` and `lookbackDays=90`
  defaults; confirmed scheduler logs `SKIPPED` with `placeholder` key and
  does not advance cursors.
- **Tests:** scheduler unit test + cursor repository test.
- **Caveats:** cursor table is part of the operational contract — see
  [ADR 0003](docs/adr/0003-90-day-self-healing-backfill.md) for the recovery
  path.

### 3. Cron-status page + 90-day dashboard option

- **Prompt summary:** frontend page to show cron job state; add 90-day option
  to the dashboard range.
- **AI scope:** new `/cron` page in the web app + new `90d` value in the
  range picker + corresponding `window=90d` plumbing through to
  `top-drops`. Backend side, the existing `/api/v1/backfill/cursors` endpoint
  was sufficient.
- **Human review:** UX walkthrough; confirmed `hoursBehind` calculation
  matches `now - last_completed_hour` truncated to hours.
- **Tests:** web-side Vitest case for the new page (see web AI_USAGE).
- **Caveats:** none.

### 4. Admin API-key UI + endpoint

- **Prompt summary:** give the admin a place to paste the Meltwater API key
  without redeploying.
- **AI scope:** `MeltwaterAdminController` + `MeltwaterApiKeyResolver` +
  `V4__app_setting.sql` + `app_setting` entity; frontend `AdminPage`.
- **Human review:** confirmed `AtomicReference` swap is thread-safe;
  validated placeholder blacklist behaviour with `dummy`, `placeholder`,
  `your-…` values.
- **Tests:** resolver unit test (env → DB → unconfigured), controller test
  (`GET`/`PUT`/`DELETE` flows).
- **Caveats:** endpoint is **unauthenticated** — see
  [ADR 0005](docs/adr/0005-admin-managed-api-key.md) and
  [ADR 0004](docs/adr/0004-drop-admin-token-gate.md).

### 5. Removal of `INCEPTION_ADMIN_TOKEN`

- **Prompt summary:** `MELTWATER_API_KEY` should be the only token.
- **AI scope:** removed the `inception.admin.token` property, the request
  filter, the `X-Admin-Token` plumbing in the frontend, and all related
  tests. Updated banner strings in `MeltwaterSearchClient`.
- **Human review:** grep for residual `admin.token` / `X-Admin-Token` /
  `INCEPTION_ADMIN_TOKEN` across java/yml/ts/tsx/md/sh — zero hits remain.
- **Tests:** existing controller tests pass without the token header.
- **Caveats:** see [ADR 0004](docs/adr/0004-drop-admin-token-gate.md).

### 6. Stale-banner cleanup

- **Prompt summary:** startup banner still mentioned "admin token required"
  even after ADR 0004.
- **AI scope:** one-line edit in `MeltwaterSearchClient.java`.
- **Human review:** confirmed banner now reads "from the admin UI."
- **Tests:** none — log-string-only.
- **Caveats:** none.

## Reproducibility

To re-run the verification gate that AI-authored changes were checked
against:

```bash
# from repo root
mvn -B verify

# module-targeted
mvn -pl monitor-api  -am test
mvn -pl monitor-core -am test

# package + smoke
mvn -pl monitor-app -am package -DskipTests
"$JAVA_HOME/bin/java" --enable-preview -jar monitor-app/target/monitor-app-*.jar
curl -s http://localhost:18080/api/v1/admin/meltwater-key | jq .
```
