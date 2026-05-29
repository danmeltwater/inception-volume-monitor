package com.inception.volume.alerts.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Alert thresholds. Defaults live here, overrides per (provider, source, mediaType)
 * can be applied via {@link #overrides}.
 */
@ConfigurationProperties(prefix = "inception.alerts")
public record AlertProperties(
        boolean enabled,
        Duration cooldown,
        Defaults defaults,
        Map<String, Defaults> overrides,
        Slack slack,
        Webhook webhook
) {
    public record Defaults(
            double hourlyDropPct,
            double dailyDropPct,
            int sustainedLowHours,
            double sustainedLowPct
    ) {}

    public record Slack(boolean enabled, String webhookUrl, String channel) {}
    public record Webhook(boolean enabled, String url, List<String> headers) {}
}
