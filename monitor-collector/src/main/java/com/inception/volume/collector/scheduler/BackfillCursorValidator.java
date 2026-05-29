package com.inception.volume.collector.scheduler;

import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.domain.BackfillCursorEntity;
import com.inception.volume.core.repo.BackfillCursorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Pre-flight reconciliation of {@code backfill_cursor} against the live
 * {@link ProviderRegistry} snapshot. Runs at the start of every backfill tick
 * before any HTTP call goes out, so the scheduler can trust that every tuple
 * it iterates is real, enabled, and has a cursor row.
 *
 * <p>Side effects on {@code backfill_cursor}:
 * <ul>
 *   <li><b>Missing row</b> — seeded at {@code tickTs - lookbackDays} (hour-truncated),
 *       included in the ready list.</li>
 *   <li><b>{@code source_id} drift</b> — registry's {@code source_id} for the same
 *       {@code (provider, mediaType)} no longer matches the cursor's: log a WARN, seed a
 *       new cursor row under the new {@code source_id} at {@code tickTs - lookbackDays}.
 *       The stale row stays so it can be reported by {@link BackfillCursorRepository#findStale}.</li>
 *   <li><b>All good</b> — {@code validated_at} is bumped to {@code tickTs} and the tuple
 *       is returned to the scheduler.</li>
 *   <li><b>Provider removed or disabled</b> — excluded from the ready list, cursor row
 *       untouched. Its {@code validated_at} naturally falls behind.</li>
 * </ul>
 */
@Component
public class BackfillCursorValidator {

    private static final Logger log = LoggerFactory.getLogger(BackfillCursorValidator.class);

    private final ProviderRegistry providers;
    private final BackfillCursorRepository cursors;
    private final int lookbackDays;

    public BackfillCursorValidator(ProviderRegistry providers,
                                   BackfillCursorRepository cursors,
                                   @Value("${inception.backfill.scheduler.lookbackDays:90}")
                                   int lookbackDays) {
        if (lookbackDays <= 0) {
            throw new IllegalArgumentException("lookbackDays must be > 0");
        }
        this.providers = providers;
        this.cursors = cursors;
        this.lookbackDays = lookbackDays;
    }

    public int lookbackDays() { return lookbackDays; }

    /**
     * Reconcile cursors against the registry. Returns the tuples the scheduler
     * is cleared to fetch this tick.
     */
    @Transactional
    public List<ReadyTuple> validate(Instant tickTs) {
        Instant tick = tickTs.truncatedTo(ChronoUnit.HOURS);
        Instant seedFloor = tick.minus(Duration.ofDays(lookbackDays));
        List<ReadyTuple> ready = new ArrayList<>();

        for (ProvidersConfig.Provider p : providers.snapshot()) {
            for (String mediaType : p.mediaTypes()) {
                BackfillCursorEntity existing = cursors
                        .findByTuple(p.name(), p.sourceId(), mediaType)
                        .orElse(null);

                if (existing == null) {
                    // Either brand-new tuple, or source_id has drifted for an
                    // existing (provider, mediaType). Check for drift first.
                    List<BackfillCursorEntity> sameKeyOtherSource =
                            cursors.findByKey_ProviderAndKey_MediaType(p.name(), mediaType);
                    if (!sameKeyOtherSource.isEmpty()) {
                        for (BackfillCursorEntity drift : sameKeyOtherSource) {
                            log.warn("source_id drift for provider={} mediaType={}: cursor source_id={} != registry source_id={} — seeding new cursor at {}",
                                    p.name(), mediaType,
                                    drift.getKey().getSourceId(), p.sourceId(), seedFloor);
                        }
                    } else {
                        log.info("Seeding new backfill cursor provider={} sourceId={} mediaType={} at {}",
                                p.name(), p.sourceId(), mediaType, seedFloor);
                    }
                    cursors.seedIfAbsent(p.name(), p.sourceId(), mediaType, seedFloor, tick);
                    ready.add(new ReadyTuple(p.name(), p.sourceId(), mediaType, seedFloor));
                } else {
                    cursors.markValidated(p.name(), p.sourceId(), mediaType, tick);
                    ready.add(new ReadyTuple(p.name(), p.sourceId(), mediaType,
                            existing.getLastCompletedHour()));
                }
            }
        }
        log.debug("Backfill cursor validation produced {} ready tuples at {}", ready.size(), tick);
        return ready;
    }

    /** Snapshot of a validated tuple plus the cursor we resume from. */
    public record ReadyTuple(String provider, String sourceId, String mediaType,
                             Instant cursorHour) {}
}
