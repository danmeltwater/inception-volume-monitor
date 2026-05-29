package com.inception.volume.collector.client;

/**
 * Thrown by {@link MeltwaterSearchClient} when an outgoing request is attempted
 * but {@link MeltwaterProperties#isConfigured()} is {@code false}. Refusal
 * happens before the rate-limiter is acquired and before any bytes hit the
 * wire, so a misconfigured deployment cannot burn API quota or trigger 401
 * storms upstream.
 */
public class MeltwaterApiKeyNotConfiguredException extends IllegalStateException {

    public MeltwaterApiKeyNotConfiguredException() {
        super("Meltwater API key is not configured (env MELTWATER_API_KEY missing, "
                + "blank, or matches a placeholder prefix). Refusing to send request.");
    }
}
