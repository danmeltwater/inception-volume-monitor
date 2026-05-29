package com.inception.volume.collector.scheduler;

import com.inception.volume.collector.client.MeltwaterApiKeyResolver;
import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.BackfillCursorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Self-healing 90-day backfill that runs once per hour, 10 minutes after the
 * live {@link HourlyCollectorJob} so the two never contend.
 *
 * <p>Strict order each tick:
 * <ol>
 *   <li>{@link BackfillCursorValidator#validate(Instant)} — reconcile cursors against
 *       the provider registry. <b>No HTTP call leaves the process before this returns.</b></li>
 *   <li>For each {@link BackfillCursorValidator.ReadyTuple}, walk forward up to
 *       {@code maxHoursPerTick} hours from the cursor, capped at {@code tickTs - 1h}
 *       (the live job owns the most recent completed hour).</li>
 *   <li>Each hour is fetched via {@link HourlyCollectorJob#collectOne}, reusing the
 *       existing {@code Semaphore} and {@link com.inception.volume.collector.client.MeltwaterRateLimiter}.
 *       A {@link HourlyCollectorJob.CollectionListener} advances the cursor
 *       <b>only</b> on success.</li>
 * </ol>
 */
@Component
public class BackfillScheduler {

    private static final Logger log = LoggerFactory.getLogger(BackfillScheduler.class);

    private final BackfillCursorValidator validator;
    private final BackfillCursorRepository cursors;
    private final HourlyCollectorJob collectorJob;
    private final ProviderRegistry providers;
    private final MeltwaterProperties meltwaterProps;
    private final MeltwaterApiKeyResolver keyResolver;
    private final boolean enabled;
    private final int maxHoursPerTick;

    public BackfillScheduler(BackfillCursorValidator validator,
                             BackfillCursorRepository cursors,
                             HourlyCollectorJob collectorJob,
                             ProviderRegistry providers,
                             MeltwaterProperties meltwaterProps,
                             MeltwaterApiKeyResolver keyResolver,
                             @Value("${inception.backfill.scheduler.enabled:true}")
                             boolean enabled,
                             @Value("${inception.backfill.scheduler.maxHoursPerTick:60}")
                             int maxHoursPerTick) {
        if (maxHoursPerTick <= 0) {
            throw new IllegalArgumentException("maxHoursPerTick must be > 0");
        }
        this.validator = validator;
        this.cursors = cursors;
        this.collectorJob = collectorJob;
        this.providers = providers;
        this.meltwaterProps = meltwaterProps;
        this.keyResolver = keyResolver;
        this.enabled = enabled;
        this.maxHoursPerTick = maxHoursPerTick;
    }

    @Scheduled(cron = "${inception.backfill.scheduler.cron:0 15 * * * *}")
    public void runTick() {
        if (!enabled) {
            log.debug("BackfillScheduler disabled; skipping tick");
            return;
        }
        if (!keyResolver.isConfigured()) {
            log.warn("Backfill tick SKIPPED — MELTWATER_API_KEY not configured. "
                    + "Cursors are NOT being advanced; set env or POST /api/v1/admin/meltwater-key.");
            return;
        }
        runTick(Instant.now());
    }

    /** Test-friendly entry point. */
    public void runTick(Instant now) {
        Instant tickTs = now.truncatedTo(ChronoUnit.HOURS);
        List<BackfillCursorValidator.ReadyTuple> ready = validator.validate(tickTs);
        if (ready.isEmpty()) {
            log.info("Backfill tick at {}: no validated tuples", tickTs);
            return;
        }

        Instant upperBound = tickTs.minus(1, ChronoUnit.HOURS);
        int scheduled = 0;
        for (BackfillCursorValidator.ReadyTuple t : ready) {
            ProvidersConfig.Provider provider = providers.find(t.provider()).orElse(null);
            if (provider == null) {
                // Registry changed between validate() and now; safest to skip.
                log.debug("Skipping backfill tuple — provider vanished mid-tick: {}", t);
                continue;
            }
            Instant nextStart = t.cursorHour().plus(1, ChronoUnit.HOURS);
            Instant targetEnd = earliest(upperBound,
                    nextStart.plus(maxHoursPerTick, ChronoUnit.HOURS));
            if (!nextStart.isBefore(targetEnd)) {
                log.debug("Backfill tuple caught up: {} cursor={}", t, t.cursorHour());
                continue;
            }
            HourlyCollectorJob.CollectionListener listener = cursorAdvancingListener();
            for (Instant cur = nextStart; cur.isBefore(targetEnd); cur = cur.plus(1, ChronoUnit.HOURS)) {
                Instant bucketEnd = cur.plus(1, ChronoUnit.HOURS);
                collectorJob.collectRange(cur, bucketEnd,
                        p -> p.name().equals(t.provider()),
                        m -> m.equals(t.mediaType()),
                        listener);
                scheduled++;
            }
        }
        log.info("Backfill tick at {}: scheduled {} hour units across {} tuples",
                tickTs, scheduled, ready.size());
    }

    private HourlyCollectorJob.CollectionListener cursorAdvancingListener() {
        return new HourlyCollectorJob.CollectionListener() {
            @Override
            public void onSuccess(ProvidersConfig.Provider p, String mediaType, Instant hourStart) {
                cursors.upsertCursor(p.name(), p.sourceId(), mediaType, hourStart);
            }
            @Override
            public void onFailure(ProvidersConfig.Provider p, String mediaType, Instant hourStart) {
                log.debug("Backfill fetch failed; cursor NOT advanced provider={} mediaType={} hour={}",
                        p.name(), mediaType, hourStart);
            }
        };
    }

    private static Instant earliest(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
