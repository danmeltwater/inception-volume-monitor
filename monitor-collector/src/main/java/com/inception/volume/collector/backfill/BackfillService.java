package com.inception.volume.collector.backfill;

import com.inception.volume.collector.client.MeltwaterRateLimiter;
import com.inception.volume.collector.scheduler.HourlyCollectorJob;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.domain.BackfillJobEntity;
import com.inception.volume.core.repo.BackfillJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Drives historical backfill by iterating over hourly buckets in [from, to)
 * and invoking the same collector path as the scheduled job. Tracks progress
 * via a {@code backfill_job} row so the UI can poll for completion.
 */
@Service
public class BackfillService {

    private static final Logger log = LoggerFactory.getLogger(BackfillService.class);

    private final HourlyCollectorJob job;
    private final BackfillJobRepository jobs;
    private final MeltwaterRateLimiter rateLimiter;
    private final int maxHours;

    public BackfillService(HourlyCollectorJob job,
                           BackfillJobRepository jobs,
                           MeltwaterRateLimiter rateLimiter,
                           @Value("${inception.backfill.maxHours:2160}") int maxHours) {
        this.job = job;
        this.jobs = jobs;
        this.rateLimiter = rateLimiter;
        this.maxHours = maxHours;
    }

    public int getMaxHours() { return maxHours; }

    @Transactional
    public BackfillJobView schedule(Instant from, Instant to,
                                    String providerFilter, String mediaTypeFilter) {
        Instant start = from.truncatedTo(ChronoUnit.HOURS);
        Instant end = to.truncatedTo(ChronoUnit.HOURS);
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("to must be strictly after from (hour-truncated)");
        }
        long hours = Duration.between(start, end).toHours();
        if (hours > maxHours) {
            throw new IllegalArgumentException("Backfill range " + hours
                    + "h exceeds maximum of " + maxHours + "h ("
                    + (maxHours / 24) + " days)");
        }

        UUID id = UUID.randomUUID();
        // total_hours stored is units = hours * (provider×mediaType count); estimate at request time
        // is just hours — completed/failed will track each unit individually.
        int unitsPerHour = estimateUnitsPerHour(providerFilter, mediaTypeFilter);
        int totalUnits = (int) hours * Math.max(1, unitsPerHour);

        BackfillJobEntity entity = new BackfillJobEntity(id, start, end,
                emptyToNull(providerFilter), emptyToNull(mediaTypeFilter),
                totalUnits, BackfillJobEntity.Status.RUNNING);
        entity.setScheduledHours(totalUnits);
        jobs.save(entity);

        java.util.function.Predicate<ProvidersConfig.Provider> pPred =
                providerFilter == null || providerFilter.isBlank()
                        ? p -> true
                        : p -> p.name().equalsIgnoreCase(providerFilter);
        java.util.function.Predicate<String> mPred =
                mediaTypeFilter == null || mediaTypeFilter.isBlank()
                        ? m -> true
                        : m -> m.equalsIgnoreCase(mediaTypeFilter);

        AtomicInteger remaining = new AtomicInteger(totalUnits);
        HourlyCollectorJob.CollectionListener listener = new HourlyCollectorJob.CollectionListener() {
            @Override
            public void onSuccess(ProvidersConfig.Provider provider, String mediaType, Instant hourStart) {
                jobs.incrementCompleted(id, 1);
                maybeFinalize(remaining.decrementAndGet(), id);
            }
            @Override
            public void onFailure(ProvidersConfig.Provider provider, String mediaType, Instant hourStart) {
                jobs.incrementFailed(id, 1);
                maybeFinalize(remaining.decrementAndGet(), id);
            }
        };

        log.info("Backfill job {} scheduling {} hours [{},{}) provider={} mediaType={} units={} eta={}s ({} req/s)",
                id, hours, start, end, providerFilter, mediaTypeFilter,
                totalUnits,
                (long) Math.ceil(totalUnits / rateLimiter.maxRequestsPerSecond()),
                rateLimiter.maxRequestsPerSecond());

        for (Instant cur = start; cur.isBefore(end); cur = cur.plus(1, ChronoUnit.HOURS)) {
            Instant bucketEnd = cur.plus(1, ChronoUnit.HOURS);
            job.collectRange(cur, bucketEnd, pPred, mPred, listener);
        }

        return toView(jobs.findById(id).orElse(entity));
    }

    private void maybeFinalize(int remainingUnits, UUID id) {
        if (remainingUnits > 0) return;
        jobs.findById(id).ifPresent(j -> {
            BackfillJobEntity.Status status = j.getFailedHours() == 0
                    ? BackfillJobEntity.Status.COMPLETED
                    : (j.getCompletedHours() == 0
                            ? BackfillJobEntity.Status.FAILED
                            : BackfillJobEntity.Status.COMPLETED);
            jobs.setStatus(id, status.name());
            log.info("Backfill job {} finalized status={} completed={} failed={}",
                    id, status, j.getCompletedHours(), j.getFailedHours());
        });
    }

    private int estimateUnitsPerHour(String providerFilter, String mediaTypeFilter) {
        return job.estimateUnitsPerHour(providerFilter, mediaTypeFilter);
    }

    public Optional<BackfillJobView> find(UUID id) {
        return jobs.findById(id).map(BackfillService::toView);
    }

    public List<BackfillJobView> recent() {
        return jobs.findTop50ByOrderByCreatedAtDesc().stream()
                .map(BackfillService::toView).toList();
    }

    private static BackfillJobView toView(BackfillJobEntity e) {
        return new BackfillJobView(e.getId(), e.getFromTs(), e.getToTs(),
                e.getProvider(), e.getMediaType(),
                e.getTotalHours(), e.getScheduledHours(),
                e.getCompletedHours(), e.getFailedHours(),
                e.getStatus(), e.getCreatedAt(), e.getUpdatedAt());
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
