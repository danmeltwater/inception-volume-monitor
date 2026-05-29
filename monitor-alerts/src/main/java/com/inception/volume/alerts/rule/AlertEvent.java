package com.inception.volume.alerts.rule;

import java.time.Instant;

public record AlertEvent(
        String key,
        Severity severity,
        String provider,
        String source,
        String mediaType,
        Instant hourBucket,
        String rule,
        String message,
        long observed,
        long baseline
) {
    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }
}
