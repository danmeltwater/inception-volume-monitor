package com.inception.volume.collector.backfill;

import java.time.Instant;
import java.util.List;

/**
 * Envelope for {@code GET /api/v1/backfill/cursors}: returns the active
 * scheduler config plus one {@link CursorView} per known tuple, ordered by
 * provider then mediaType. {@code generatedAt} is the hour-truncated reference
 * used to compute every row's {@link CursorView#hoursBehindNow()}.
 */
public record CursorsResponse(
        SchedulerConfigView scheduler,
        Instant generatedAt,
        List<CursorView> cursors
) {}
