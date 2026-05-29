package com.inception.volume.collector.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Process-wide spacing limiter for Meltwater calls. Guarantees no more than
 * {@code maxRequestsPerSecond} requests leave the process per second by
 * enforcing a minimum gap between successive acquisitions.
 *
 * Default 5 r/s — comfortably below Meltwater's observed 429 threshold and
 * fine for normal backfills (30 days × 2 media = 1,440 calls ≈ 4.8 min).
 * Tune via {@code meltwater.rateLimit.maxRequestsPerSecond}.
 */
@Component
public class MeltwaterRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(MeltwaterRateLimiter.class);

    private final double maxRequestsPerSecond;
    private final long intervalNanos;
    private long nextAllowedNanos;

    public MeltwaterRateLimiter(
            @Value("${meltwater.rateLimit.maxRequestsPerSecond:5}") double maxRequestsPerSecond) {
        if (maxRequestsPerSecond <= 0) {
            throw new IllegalArgumentException("maxRequestsPerSecond must be > 0");
        }
        this.maxRequestsPerSecond = maxRequestsPerSecond;
        this.intervalNanos = (long) (1_000_000_000.0 / maxRequestsPerSecond);
        this.nextAllowedNanos = System.nanoTime();
        log.info("Meltwater rate limit: {} req/s (gap = {} ms)",
                maxRequestsPerSecond, intervalNanos / 1_000_000L);
    }

    public double maxRequestsPerSecond() {
        return maxRequestsPerSecond;
    }

    /**
     * Block until the next call is allowed. Thread-safe; spaces requests
     * evenly across all callers (e.g. virtual-thread workers in the collector).
     */
    public void acquire() throws InterruptedException {
        long sleepNanos;
        synchronized (this) {
            long now = System.nanoTime();
            if (now >= nextAllowedNanos) {
                nextAllowedNanos = now + intervalNanos;
                return;
            }
            sleepNanos = nextAllowedNanos - now;
            nextAllowedNanos += intervalNanos;
        }
        TimeUnit.NANOSECONDS.sleep(sleepNanos);
    }
}
