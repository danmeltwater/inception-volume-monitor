package com.inception.volume.collector.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "inception.collector.meltwater")
public record MeltwaterProperties(
        String baseUrl,
        String apiKey,
        String clientName,
        Duration timeout,
        Integer lookbackDays,
        Integer maxSplitDepth
) {
    /**
     * Case-insensitive prefixes that mark a key as an obvious placeholder
     * rather than a real Meltwater credential. Kept short on purpose — short
     * fixture values like {@code "k"} used in unit tests must remain valid.
     */
    private static final String[] PLACEHOLDER_PREFIXES = {
            "dummy", "your-", "placeholder", "<", "todo", "changeme", "fake", "test-"
    };

    public MeltwaterProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://mi.content.fairhair.ai";
        }
        if (clientName == null || clientName.isBlank()) {
            clientName = "consoltools";
        }
        if (timeout == null) {
            timeout = Duration.ofSeconds(60);
        }
        if (lookbackDays == null) {
            lookbackDays = 365;
        }
        if (maxSplitDepth == null) {
            // 1h -> 30m -> 15m -> 5m == depth 3
            maxSplitDepth = 3;
        }
    }

    /**
     * @return {@code true} only when {@link #apiKey()} is non-blank and does
     * not start with any of {@link #PLACEHOLDER_PREFIXES} (case-insensitive).
     * Used by the search client and schedulers to short-circuit before any
     * HTTP request leaves the process.
     */
    public boolean isConfigured() {
        return keyIsConfigured(apiKey);
    }

    /**
     * Predicate form of {@link #isConfigured()} usable on any candidate string
     * (e.g. an inbound admin-set value before persistence). Same rules: non-blank
     * and not starting with one of {@link #PLACEHOLDER_PREFIXES}.
     */
    public static boolean keyIsConfigured(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String lower = candidate.trim().toLowerCase(java.util.Locale.ROOT);
        for (String prefix : PLACEHOLDER_PREFIXES) {
            if (lower.startsWith(prefix)) {
                return false;
            }
        }
        return true;
    }
}
