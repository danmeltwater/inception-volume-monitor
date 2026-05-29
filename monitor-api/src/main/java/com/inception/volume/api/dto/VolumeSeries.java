package com.inception.volume.api.dto;

import java.time.Instant;
import java.util.List;

public record VolumeSeries(
        String provider,
        String source,
        String mediaType,
        String granularity,
        List<Point> points,
        long total
) {
    public record Point(Instant bucket, long count) {}
}
