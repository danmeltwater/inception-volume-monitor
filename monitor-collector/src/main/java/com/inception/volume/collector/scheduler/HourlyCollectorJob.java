package com.inception.volume.collector.scheduler;

import com.inception.volume.collector.client.MeltwaterApiKeyResolver;
import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.VolumeHourlyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * Runs at 5 minutes past every hour and collects the previous full hour
 * for every configured provider × mediaType. Bounded concurrency.
 */
@Component
public class HourlyCollectorJob {

    private static final Logger log = LoggerFactory.getLogger(HourlyCollectorJob.class);

    private final ProviderRegistry providers;
    private final VolumeCollectorService collector;
    private final VolumeHourlyRepository repository;
    private final MeltwaterProperties meltwaterProps;
    private final MeltwaterApiKeyResolver keyResolver;
    private final Semaphore concurrency;
    private final Executor executor = Executors.newVirtualThreadPerTaskExecutor();

    public HourlyCollectorJob(ProviderRegistry providers,
                              VolumeCollectorService collector,
                              VolumeHourlyRepository repository,
                              MeltwaterProperties meltwaterProps,
                              MeltwaterApiKeyResolver keyResolver) {
        this.providers = providers;
        this.collector = collector;
        this.repository = repository;
        this.meltwaterProps = meltwaterProps;
        this.keyResolver = keyResolver;
        this.concurrency = new Semaphore(4);
    }

    @Scheduled(cron = "${inception.collector.cron:0 5 * * * *}")
    public void runHourly() {
        if (!keyResolver.isConfigured()) {
            log.warn("Hourly collection SKIPPED — MELTWATER_API_KEY not configured. "
                    + "Set the env var or POST a key to /api/v1/admin/meltwater-key to resume collection.");
            return;
        }
        Instant now = Instant.now();
        Instant hourEnd = now.truncatedTo(ChronoUnit.HOURS);
        Instant hourStart = hourEnd.minus(1, ChronoUnit.HOURS);
        log.info("Hourly collection start for bucket [{}, {})", hourStart, hourEnd);
        collectRange(hourStart, hourEnd);
    }

    public void collectRange(Instant hourStart, Instant hourEnd) {
        collectRange(hourStart, hourEnd, p -> true, m -> true, null);
    }

    /**
     * Schedules per-hour work for providers/mediaTypes matching the filters.
     * When {@code listener} is non-null, callbacks fire after each successful or failed unit.
     */
    public void collectRange(Instant hourStart, Instant hourEnd,
                             java.util.function.Predicate<ProvidersConfig.Provider> providerFilter,
                             java.util.function.Predicate<String> mediaTypeFilter,
                             CollectionListener listener) {
        for (ProvidersConfig.Provider p : providers.snapshot()) {
            if (!providerFilter.test(p)) continue;
            for (String mediaType : p.mediaTypes()) {
                if (!mediaTypeFilter.test(mediaType)) continue;
                executor.execute(() -> collectOne(p, mediaType, hourStart, hourEnd, listener));
            }
        }
    }

    @Transactional
    public void collectOne(ProvidersConfig.Provider p, String mediaType,
                           Instant hourStart, Instant hourEnd) {
        collectOne(p, mediaType, hourStart, hourEnd, null);
    }

    @Transactional
    public void collectOne(ProvidersConfig.Provider p, String mediaType,
                           Instant hourStart, Instant hourEnd, CollectionListener listener) {
        boolean success = false;
        try {
            concurrency.acquire();
            try {
                long count = collector.collect(p.name(), p.providerType(), p.sourceId(),
                        mediaType, hourStart, hourEnd);
                repository.upsert(p.name(), p.sourceId(), mediaType, hourStart, count, Instant.now());
                log.info("Collected provider={} source={} mediaType={} hour={} count={}",
                        p.name(), p.sourceId(), mediaType, hourStart, count);
                success = true;
            } finally {
                concurrency.release();
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Failed to collect provider={} source={} mediaType={} hour={}: {}",
                    p.name(), p.sourceId(), mediaType, hourStart, e.toString());
        } finally {
            if (listener != null) {
                if (success) listener.onSuccess(p, mediaType, hourStart);
                else listener.onFailure(p, mediaType, hourStart);
            }
        }
    }

    public interface CollectionListener {
        void onSuccess(ProvidersConfig.Provider provider, String mediaType, Instant hourStart);
        void onFailure(ProvidersConfig.Provider provider, String mediaType, Instant hourStart);
    }

    /**
     * Counts (provider × mediaType) units that would be scheduled per hour for the given filter.
     * Used by backfill to budget total work in advance.
     */
    public int estimateUnitsPerHour(String providerFilter, String mediaTypeFilter) {
        int n = 0;
        for (ProvidersConfig.Provider p : providers.snapshot()) {
            if (providerFilter != null && !providerFilter.isBlank()
                    && !p.name().equalsIgnoreCase(providerFilter)) continue;
            for (String m : p.mediaTypes()) {
                if (mediaTypeFilter != null && !mediaTypeFilter.isBlank()
                        && !m.equalsIgnoreCase(mediaTypeFilter)) continue;
                n++;
            }
        }
        return n;
    }
}
