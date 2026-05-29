package com.inception.volume.collector.backfill;

/**
 * Static snapshot of the backfill scheduler's runtime configuration, surfaced
 * alongside {@link CursorView}s so the dashboard can render the active cron
 * cadence and per-tick budget without a second round trip.
 */
public record SchedulerConfigView(
        boolean enabled,
        String cron,
        int lookbackDays,
        int maxHoursPerTick
) {}
