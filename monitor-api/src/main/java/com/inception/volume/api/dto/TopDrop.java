package com.inception.volume.api.dto;

public record TopDrop(
        String provider,
        String source,
        String mediaType,
        long currentTotal,
        long previousTotal,
        long delta,
        Double deltaPct
) {}
