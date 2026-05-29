package com.inception.volume.api.dto;

import java.time.Instant;

public record VolumeDelta(
        String provider,
        String source,
        String mediaType,
        String window,
        String compareTo,
        Instant currentFrom,
        Instant currentTo,
        long currentTotal,
        Instant baselineFrom,
        Instant baselineTo,
        long baselineTotal,
        double deltaPct
) {}
