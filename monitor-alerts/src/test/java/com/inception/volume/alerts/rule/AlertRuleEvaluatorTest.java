package com.inception.volume.alerts.rule;

import com.inception.volume.alerts.config.AlertProperties;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.VolumeHourlyRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AlertRuleEvaluatorTest {

    @Test
    void firesHourlyDropAlertWhenBelowThreshold() {
        VolumeHourlyRepository repo = mock(VolumeHourlyRepository.class);
        ProviderRegistry providers = mock(ProviderRegistry.class);
        when(providers.snapshot()).thenReturn(List.of(
                new ProvidersConfig.Provider("youtube", "ir", "social:youtube", List.of("vi"))
        ));
        AlertProperties props = new AlertProperties(
                true, Duration.ofHours(1),
                new AlertProperties.Defaults(0.5, 0.4, 0, 0.4),
                Map.of(), null, null);

        Instant now = Instant.parse("2025-01-08T12:30:00Z");
        when(repo.sumWindow(eq("youtube"), eq("social:youtube"), eq("vi"), any(), any()))
                .thenReturn(10L, 100L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);

        AlertRuleEvaluator e = new AlertRuleEvaluator(repo, providers, props);
        List<AlertEvent> evs = e.evaluate(now);

        assertThat(evs).anyMatch(ev -> ev.rule().equals("hourly_drop_pct")
                && ev.severity() == AlertEvent.Severity.HIGH);
    }
}
