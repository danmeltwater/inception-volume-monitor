package com.inception.volume.collector.scheduler;

import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.collector.client.MeltwaterSearchClient;
import com.inception.volume.collector.client.SearchRequest;
import com.inception.volume.collector.client.TooManyDocumentsException;
import io.github.resilience4j.retry.annotation.Retry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Calls the Meltwater Search API for a single (provider, sourceId, mediaType) over
 * [start, end). On a 2001 "too many documents" error it splits the range and
 * recursively sums the parts up to {@link MeltwaterProperties#maxSplitDepth()}.
 *
 * Splitting strategy: each recursion halves the number of buckets in the level above:
 *   depth 0: 1 bucket  (the full hour)
 *   depth 1: 2 buckets (30 min each)
 *   depth 2: 4 buckets (15 min each)
 *   depth 3: 12 buckets (5 min each)
 *
 * Once {@code maxSplitDepth} is reached and we still see 2001, we re-throw.
 */
@Component
public class VolumeCollectorService {

    private static final Logger log = LoggerFactory.getLogger(VolumeCollectorService.class);

    private final MeltwaterSearchClient client;
    private final MeltwaterProperties props;
    private final MeterRegistry meters;

    public VolumeCollectorService(MeltwaterSearchClient client,
                                  MeltwaterProperties props,
                                  MeterRegistry meters) {
        this.client = client;
        this.props = props;
        this.meters = meters;
    }

    @Retry(name = "meltwater")
    public long collect(String provider, String providerType, String sourceId,
                        String mediaType, Instant start, Instant end) {
        Tags tags = Tags.of("provider", provider, "source", sourceId, "mediaType", mediaType);
        Timer.Sample sample = Timer.start(meters);
        try {
            long result = collectWithSplit(providerType, sourceId, mediaType, start, end, 0);
            meters.gauge("inception_collector_docs_total",
                    tags, result);
            return result;
        } catch (Exception e) {
            Counter.builder("inception_collector_errors_total")
                    .tags(tags.and("reason", e.getClass().getSimpleName()))
                    .register(meters)
                    .increment();
            throw e;
        } finally {
            sample.stop(Timer.builder("inception_collector_duration_seconds")
                    .tags(tags)
                    .register(meters));
        }
    }

    long collectWithSplit(String providerType, String sourceId, String mediaType,
                          Instant start, Instant end, int depth) {
        SearchRequest req = new SearchRequest(providerType, sourceId, mediaType, start, end);
        try {
            return client.countDocuments(req);
        } catch (TooManyDocumentsException e) {
            if (depth >= props.maxSplitDepth()) {
                log.warn("Reached max split depth {} for {}/{}/{} [{}, {}) — re-throwing",
                        depth, providerType, sourceId, mediaType, start, end);
                throw e;
            }
            List<Instant[]> parts = split(start, end, depth);
            log.debug("Splitting {}/{}/{} [{}, {}) into {} parts at depth {}",
                    providerType, sourceId, mediaType, start, end, parts.size(), depth + 1);
            long total = 0L;
            for (Instant[] part : parts) {
                total += collectWithSplit(providerType, sourceId, mediaType,
                        part[0], part[1], depth + 1);
            }
            return total;
        }
    }

    /**
     * Splits the range [start, end) into N equal slices.
     * depth 0 -> 2 slices, depth 1 -> 2 sub-slices (so 4 total at depth 2),
     * depth 2 -> 3 sub-slices (so 12 total at depth 3 — gives 5-min buckets from a 60-min start).
     */
    private List<Instant[]> split(Instant start, Instant end, int depth) {
        int slices = switch (depth) {
            case 0 -> 2;  // 60m -> 2 x 30m
            case 1 -> 2;  // 30m -> 2 x 15m
            default -> 3; // 15m -> 3 x 5m
        };
        Duration total = Duration.between(start, end);
        Duration slice = total.dividedBy(slices);
        List<Instant[]> out = new ArrayList<>(slices);
        Instant cur = start;
        for (int i = 0; i < slices; i++) {
            Instant next = (i == slices - 1) ? end : cur.plus(slice);
            out.add(new Instant[]{cur, next});
            cur = next;
        }
        return out;
    }
}
