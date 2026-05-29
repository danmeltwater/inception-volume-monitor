package com.inception.volume.api.service;

import com.inception.volume.api.dto.TopDrop;
import com.inception.volume.api.dto.VolumeDelta;
import com.inception.volume.api.dto.VolumeSeries;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.VolumeHourlyRepository;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class VolumeQueryService {

    private final VolumeHourlyRepository repo;
    private final ProviderRegistry providers;

    public VolumeQueryService(VolumeHourlyRepository repo, ProviderRegistry providers) {
        this.repo = repo;
        this.providers = providers;
    }

    public List<ProvidersConfig.Provider> listProviders() {
        return providers.snapshot();
    }

    public VolumeSeries series(String provider, String source, String mediaType,
                               Instant from, Instant to, String granularity) {
        String g = normalizeGranularity(granularity);
        List<Object[]> rows = repo.aggregate(g, provider, source, mediaType, from, to);
        long total = 0L;
        List<VolumeSeries.Point> points = rows.stream().map(r -> {
            Instant bucket = toInstant(r[0]);
            long count = ((Number) r[1]).longValue();
            return new VolumeSeries.Point(bucket, count);
        }).toList();
        for (var p : points) total += p.count();
        return new VolumeSeries(provider, source, mediaType, g, points, total);
    }

    public VolumeDelta delta(String provider, String source, String mediaType,
                             String window, String compareTo) {
        Duration win = parseWindow(window);
        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant curFrom = now.minus(win);
        Instant curTo = now;

        Instant baseFrom;
        Instant baseTo;
        String mode = compareTo == null ? "previous" : compareTo;
        switch (mode) {
            case "same_day_last_week" -> {
                baseTo = curTo.minus(Duration.ofDays(7));
                baseFrom = curFrom.minus(Duration.ofDays(7));
            }
            case "previous" -> {
                baseTo = curFrom;
                baseFrom = curFrom.minus(win);
            }
            default -> throw new IllegalArgumentException("Unknown compareTo: " + compareTo);
        }

        long cur = repo.sumWindow(provider, source, mediaType, curFrom, curTo);
        long base = repo.sumWindow(provider, source, mediaType, baseFrom, baseTo);
        double pct = base == 0 ? 0.0 : ((double) (cur - base)) / base;
        return new VolumeDelta(provider, source, mediaType, window, mode,
                curFrom, curTo, cur, baseFrom, baseTo, base, pct);
    }

    public List<TopDrop> topDrops(String window, int limit) {
        Duration win = parseWindow(window);
        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant curFrom = now.minus(win);
        Instant curTo = now;
        Instant prevTo = curFrom;
        Instant prevFrom = curFrom.minus(win);
        return repo.topDrops(curFrom, curTo, prevFrom, prevTo, limit)
                .stream()
                .map(r -> {
                    String provider = (String) r[0];
                    String source = (String) r[1];
                    String media = (String) r[2];
                    long cur = ((Number) r[3]).longValue();
                    long prev = ((Number) r[4]).longValue();
                    long delta = cur - prev;
                    Double pct = prev == 0 ? null : ((double) delta) / prev;
                    return new TopDrop(provider, source, media, cur, prev, delta, pct);
                })
                .toList();
    }

    private static String normalizeGranularity(String g) {
        if (g == null) return "hour";
        return switch (g.toLowerCase()) {
            case "hour", "day", "week", "month" -> g.toLowerCase();
            default -> throw new IllegalArgumentException("Invalid granularity: " + g);
        };
    }

    static Duration parseWindow(String window) {
        if (window == null || window.isBlank()) return Duration.ofHours(24);
        String w = window.trim().toLowerCase();
        return switch (w) {
            case "hour", "1h" -> Duration.ofHours(1);
            case "day", "24h" -> Duration.ofHours(24);
            case "week", "7d" -> Duration.ofDays(7);
            case "month", "30d" -> Duration.ofDays(30);
            default -> {
                if (w.endsWith("h")) yield Duration.ofHours(Long.parseLong(w.substring(0, w.length() - 1)));
                if (w.endsWith("d")) yield Duration.ofDays(Long.parseLong(w.substring(0, w.length() - 1)));
                throw new IllegalArgumentException("Invalid window: " + window);
            }
        };
    }

    private static Instant toInstant(Object o) {
        if (o instanceof Instant i) return i;
        if (o instanceof Timestamp ts) return ts.toInstant();
        if (o instanceof java.util.Date d) return d.toInstant();
        if (o instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        throw new IllegalArgumentException("Unsupported timestamp type: " + o.getClass());
    }
}
