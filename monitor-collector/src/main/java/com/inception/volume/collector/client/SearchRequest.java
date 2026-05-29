package com.inception.volume.collector.client;

import java.time.Instant;

public record SearchRequest(
        String providerType,
        String sourceId,
        String mediaType,
        Instant rangeStart,
        Instant rangeEnd
) {}
