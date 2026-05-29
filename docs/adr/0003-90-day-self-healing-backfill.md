# 0003 — 90-day self-healing backfill with per-tuple cursor

- **Status:** Accepted
- **Date:** 2026-05

## Context

The hourly collector only covers the *previous* full hour. Operationally we
need 90 days of history for every `(provider, sourceId, mediaType)` tuple so
the dashboard's 90-day range works for brand-new providers and so any
ingestion outage can be repaired without operator intervention. Requirements:

1. Start from 90 days back and walk forward.
2. Never re-fetch a window that has already been persisted.
3. Survive restarts (durable progress).
4. Stay well under Meltwater rate limits — leave headroom for the hourly job
   and ad-hoc backfills.
5. Skip silently when the API key is not configured (no upstream traffic, no
   error noise).

## Decision

- Introduce a `backfill_cursor` table keyed by `(provider, source_id, media_type)`
  with `last_completed_hour`, `validated_at`, `updated_at`
  (migration `V3__backfill_cursor.sql`).
- Run `BackfillScheduler` on cron `0 15 * * * *` (15 minutes past the hour) so
  it does not collide with the hourly collector at `:05` or alert evaluation at
  `:*/15`.
- Each tick processes at most
  `inception.backfill.scheduler.maxHoursPerTick` (default 60) hours per tuple
  starting at `last_completed_hour + 1`. Lookback is bounded by
  `inception.backfill.scheduler.lookbackDays` (default 90).
- The job no-ops when `MeltwaterApiKeyResolver.isConfigured()` returns false
  and logs `Backfill tick SKIPPED — … Cursors are NOT being advanced.` so
  operators can see *why* progress stalled.

## Consequences

- Self-healing: a multi-day outage is repaired automatically — no human runs
  `POST /api/v1/backfill`.
- Bounded blast radius: a misconfigured cursor cannot cause a runaway because
  `maxHoursPerTick` caps work per tick and `lookbackDays` caps total work.
- The cursor table becomes part of the operational contract; deleting a row
  causes the scheduler to re-discover that tuple from 90 days back on the next
  tick. This is the documented recovery path.
- Adds a new public read-only endpoint `GET /api/v1/backfill/cursors`
  consumed by the web `/cron` page — operators can see how many hours behind
  each tuple is.
