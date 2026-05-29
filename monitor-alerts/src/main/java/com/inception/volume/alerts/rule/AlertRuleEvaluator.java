package com.inception.volume.alerts.rule;

import com.inception.volume.alerts.config.AlertProperties;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.VolumeHourlyRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates rules per (provider, source, mediaType) for the most recently
 * closed hour bucket. Returns a list of triggered events (not yet de-duplicated).
 */
@Component
public class AlertRuleEvaluator {

    private final VolumeHourlyRepository repo;
    private final ProviderRegistry providers;
    private final AlertProperties props;

    public AlertRuleEvaluator(VolumeHourlyRepository repo,
                              ProviderRegistry providers,
                              AlertProperties props) {
        this.repo = repo;
        this.providers = providers;
        this.props = props;
    }

    public List<AlertEvent> evaluate(Instant now) {
        List<AlertEvent> events = new ArrayList<>();
        Instant hourEnd = now.truncatedTo(ChronoUnit.HOURS);
        Instant hourStart = hourEnd.minus(1, ChronoUnit.HOURS);

        for (ProvidersConfig.Provider p : providers.snapshot()) {
            for (String media : p.mediaTypes()) {
                AlertProperties.Defaults cfg = resolveCfg(p.name(), p.sourceId(), media);
                evaluateHourlyDrop(events, p, media, hourStart, hourEnd, cfg);
                evaluateDailyDrop(events, p, media, hourEnd, cfg);
                evaluateSustainedLow(events, p, media, hourEnd, cfg);
            }
        }
        return events;
    }

    private void evaluateHourlyDrop(List<AlertEvent> out, ProvidersConfig.Provider p, String media,
                                    Instant hourStart, Instant hourEnd, AlertProperties.Defaults cfg) {
        long current = repo.sumWindow(p.name(), p.sourceId(), media, hourStart, hourEnd);
        Instant baseStart = hourStart.minus(Duration.ofDays(1));
        Instant baseEnd = hourEnd.minus(Duration.ofDays(1));
        long baseline = repo.sumWindow(p.name(), p.sourceId(), media, baseStart, baseEnd);
        if (baseline <= 0) return;
        double threshold = (1.0 - cfg.hourlyDropPct()) * baseline;
        if (current < threshold) {
            String key = "%s|%s|%s|hourly_drop|%s".formatted(p.name(), p.sourceId(), media, hourStart);
            out.add(new AlertEvent(key, AlertEvent.Severity.HIGH,
                    p.name(), p.sourceId(), media, hourStart, "hourly_drop_pct",
                    "Hourly volume dropped >%.0f%% vs same hour yesterday (%d vs %d)"
                            .formatted(cfg.hourlyDropPct() * 100, current, baseline),
                    current, baseline));
        }
    }

    private void evaluateDailyDrop(List<AlertEvent> out, ProvidersConfig.Provider p, String media,
                                   Instant hourEnd, AlertProperties.Defaults cfg) {
        Instant dayStart = hourEnd.truncatedTo(ChronoUnit.DAYS);
        long today = repo.sumWindow(p.name(), p.sourceId(), media, dayStart, hourEnd);
        long hoursElapsed = Math.max(1, Duration.between(dayStart, hourEnd).toHours());

        long rollingSum = 0L;
        int validDays = 0;
        for (int d = 1; d <= 7; d++) {
            Instant from = dayStart.minus(Duration.ofDays(d));
            Instant to = from.plus(Duration.ofHours(hoursElapsed));
            long v = repo.sumWindow(p.name(), p.sourceId(), media, from, to);
            if (v > 0) { rollingSum += v; validDays++; }
        }
        if (validDays == 0) return;
        long baseline = rollingSum / validDays;
        if (baseline <= 0) return;
        double threshold = (1.0 - cfg.dailyDropPct()) * baseline;
        if (today < threshold) {
            String key = "%s|%s|%s|daily_drop|%s".formatted(p.name(), p.sourceId(), media, dayStart);
            out.add(new AlertEvent(key, AlertEvent.Severity.MEDIUM,
                    p.name(), p.sourceId(), media, dayStart, "daily_drop_pct",
                    "Daily running total %d below 7-day same-time-of-day avg %d (>%.0f%% drop)"
                            .formatted(today, baseline, cfg.dailyDropPct() * 100),
                    today, baseline));
        }
    }

    private void evaluateSustainedLow(List<AlertEvent> out, ProvidersConfig.Provider p, String media,
                                      Instant hourEnd, AlertProperties.Defaults cfg) {
        int n = cfg.sustainedLowHours();
        if (n <= 0) return;
        int lowCount = 0;
        for (int i = 1; i <= n; i++) {
            Instant end = hourEnd.minus(Duration.ofHours(i - 1L));
            Instant start = end.minus(Duration.ofHours(1));
            long cur = repo.sumWindow(p.name(), p.sourceId(), media, start, end);
            long base = repo.sumWindow(p.name(), p.sourceId(), media,
                    start.minus(Duration.ofDays(1)), end.minus(Duration.ofDays(1)));
            if (base <= 0) return;
            if (cur < (1.0 - cfg.sustainedLowPct()) * base) {
                lowCount++;
            }
        }
        if (lowCount >= n) {
            String key = "%s|%s|%s|sustained_low|%s".formatted(p.name(), p.sourceId(), media, hourEnd);
            out.add(new AlertEvent(key, AlertEvent.Severity.CRITICAL,
                    p.name(), p.sourceId(), media, hourEnd, "sustained_low",
                    "Sustained low: %d consecutive hours below baseline".formatted(n),
                    0L, 0L));
        }
    }

    private AlertProperties.Defaults resolveCfg(String provider, String source, String media) {
        if (props.overrides() != null) {
            String key = provider + "|" + source + "|" + media;
            AlertProperties.Defaults o = props.overrides().get(key);
            if (o != null) return o;
            o = props.overrides().get(provider);
            if (o != null) return o;
        }
        return props.defaults();
    }
}
