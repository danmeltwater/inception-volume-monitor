package com.inception.volume.collector.backfill;

import java.time.Instant;

/**
 * Snapshot of a {@code backfill_cursor} row for read-only JSON exposure.
 *
 * <p>{@code hoursBehindNow} is computed against the request-time tick floor and
 * is therefore stable for the duration of a single response.
 */
public record CursorView(
        String provider,
        String sourceId,
        String mediaType,
        Instant lastCompletedHour,
        Instant validatedAt,
        Instant updatedAt,
        long hoursBehindNow
) {}
