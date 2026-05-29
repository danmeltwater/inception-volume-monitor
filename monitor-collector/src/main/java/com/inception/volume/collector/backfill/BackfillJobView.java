package com.inception.volume.collector.backfill;

import java.time.Instant;
import java.util.UUID;

/**
 * Snapshot of a backfill job's progress, suitable for JSON response bodies.
 */
public record BackfillJobView(
        UUID id,
        Instant from,
        Instant to,
        String provider,
        String mediaType,
        int totalHours,
        int scheduledHours,
        int completedHours,
        int failedHours,
        String status,
        Instant createdAt,
        Instant updatedAt
) {}
