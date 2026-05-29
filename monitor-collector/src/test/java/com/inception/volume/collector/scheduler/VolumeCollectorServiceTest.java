package com.inception.volume.collector.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.collector.client.MeltwaterSearchClient;
import com.inception.volume.collector.client.TooManyDocumentsException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VolumeCollectorServiceTest {

    @Test
    void splitsOnTooManyDocumentsUntilSuccess() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        MeltwaterProperties props = new MeltwaterProperties(null, "k", null, null, null, 3);
        VolumeCollectorService svc = new VolumeCollectorService(client, props, new SimpleMeterRegistry());

        when(client.countDocuments(any()))
                .thenThrow(new TooManyDocumentsException("2001"))
                .thenThrow(new TooManyDocumentsException("2001"))
                .thenReturn(10L).thenReturn(20L)
                .thenThrow(new TooManyDocumentsException("2001"))
                .thenReturn(30L).thenReturn(40L);

        Instant start = Instant.parse("2025-01-01T00:00:00Z");
        Instant end = Instant.parse("2025-01-01T01:00:00Z");
        long total = svc.collectWithSplit("ir", "social:youtube", "vi", start, end, 0);

        assertThat(total).isEqualTo(100L);
        verify(client, times(7)).countDocuments(any());
    }

    @Test
    void rethrowsOnceMaxSplitDepthReached() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        MeltwaterProperties props = new MeltwaterProperties(null, "k", null, null, null, 1);
        VolumeCollectorService svc = new VolumeCollectorService(client, props, new SimpleMeterRegistry());

        when(client.countDocuments(any())).thenThrow(new TooManyDocumentsException("2001"));

        assertThatThrownBy(() -> svc.collectWithSplit("ir", "s", "vi",
                Instant.parse("2025-01-01T00:00:00Z"),
                Instant.parse("2025-01-01T01:00:00Z"), 0))
                .isInstanceOf(TooManyDocumentsException.class);
    }
}
