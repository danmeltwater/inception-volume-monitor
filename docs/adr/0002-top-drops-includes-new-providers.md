# 0002 — Top-Drops includes brand-new providers

- **Status:** Accepted
- **Date:** 2026-05

## Context

`GET /api/v1/volumes/top-drops` originally filtered out any
`(provider, sourceId, mediaType)` tuple that lacked a previous-window bucket to
compare against. The query used an `INNER JOIN` (and `HAVING prev > 0`) against
the historical aggregate. As a result:

- Providers added via the UI Provider dialog (e.g. `instagram`) never appeared
  in the Top-Drops table, even after a 12-hour backfill, because there was no
  prior hour for the very first ingestion.
- Operators interpreted the absence as "ingestion is failing" when in fact
  ingestion was healthy but the row was being silently dropped by the SQL.

## Decision

- Change the backing query to a `LEFT JOIN` and `COALESCE(prev_count, 0)`.
- Surface `prevCount` as `0` and `dropPct` as `null` in the DTO when there is
  no prior bucket. Do **not** invent a synthetic 100% drop.
- Frontend `TopDropsTable` renders `dropPct == null` as the em-dash placeholder
  (`—`) and sorts nulls to the bottom of the list while keeping numeric drops
  in descending order.
- Cover the new behaviour with a unit/controller test: a provider with only a
  current bucket appears in the response with `prev = 0` and `dropPct = null`.

## Consequences

- Operators see every active tuple at every refresh; brand-new providers
  surface immediately.
- The DTO field `dropPct` becomes nullable in the public API — clients must
  handle `null`. Existing consumers checked numerically anyway so the breakage
  surface is small, but it is a behavioural change worth noting in release
  notes.
- Sorting is a two-key comparator (`dropPct DESC NULLS LAST`) rather than a
  single numeric sort. Trivial in code, but a place future bugs can land if
  someone "simplifies" it.
