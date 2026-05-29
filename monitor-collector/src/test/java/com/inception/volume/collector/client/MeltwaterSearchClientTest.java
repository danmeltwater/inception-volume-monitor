package com.inception.volume.collector.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inception.volume.core.repo.AppSettingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MeltwaterSearchClientTest {

    private static MeltwaterApiKeyResolver resolverFor(MeltwaterProperties props) {
        AppSettingRepository settings = mock(AppSettingRepository.class);
        when(settings.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());
        return new MeltwaterApiKeyResolver(props, settings);
    }

    @Test
    void refusesRequestWhenApiKeyMissing() {
        RestClient restClient = mock(RestClient.class);
        MeltwaterRateLimiter rateLimiter = mock(MeltwaterRateLimiter.class);
        MeltwaterProperties props = new MeltwaterProperties(
                null, "", null, null, null, null);
        MeltwaterApiKeyResolver resolver = resolverFor(props);

        MeltwaterSearchClient client = new MeltwaterSearchClient(
                restClient, new ObjectMapper(), props, rateLimiter, resolver);

        SearchRequest req = new SearchRequest(
                "ir", "social:instagram", "sc",
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"));

        assertThatExceptionOfType(MeltwaterApiKeyNotConfiguredException.class)
                .isThrownBy(() -> client.countDocuments(req));

        // Critical: nothing reached the wire or the rate limiter.
        verifyNoInteractions(restClient, rateLimiter);
    }

    @Test
    void refusesRequestWhenApiKeyIsPlaceholder() {
        RestClient restClient = mock(RestClient.class);
        MeltwaterRateLimiter rateLimiter = mock(MeltwaterRateLimiter.class);
        MeltwaterProperties props = new MeltwaterProperties(
                null, "dummy-key-for-startup", null, null, null, null);
        MeltwaterApiKeyResolver resolver = resolverFor(props);

        MeltwaterSearchClient client = new MeltwaterSearchClient(
                restClient, new ObjectMapper(), props, rateLimiter, resolver);

        SearchRequest req = new SearchRequest(
                "ir", "social:instagram", "sc",
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"));

        assertThatExceptionOfType(MeltwaterApiKeyNotConfiguredException.class)
                .isThrownBy(() -> client.countDocuments(req));

        verifyNoInteractions(restClient, rateLimiter);
    }
}
