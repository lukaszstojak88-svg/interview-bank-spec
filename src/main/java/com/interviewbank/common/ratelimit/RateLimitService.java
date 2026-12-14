package com.interviewbank.common.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Two token buckets per client IP: one for question generation, one for answer evaluation (FR-038).
 * Buckets live in a bounded Caffeine cache that forgets idle clients, so the map cannot grow forever.
 */
@Service
public class RateLimitService {

    /** Result of one attempt; {@code retryAfterSeconds} is 0 when the call is allowed. */
    public record Decision(boolean allowed, long retryAfterSeconds) {
    }

    private record Key(String ip, RateLimitedOperation operation) {
    }

    private final RateLimitProperties properties;
    private final TimeMeter timeMeter;
    private final Cache<Key, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterAccess(Duration.ofMinutes(10))
            .build();

    @Autowired
    public RateLimitService(RateLimitProperties properties) {
        this(properties, TimeMeter.SYSTEM_NANOTIME);
    }

    RateLimitService(RateLimitProperties properties, TimeMeter timeMeter) {
        this.properties = properties;
        this.timeMeter = timeMeter;
    }

    public Decision tryConsume(String ip, RateLimitedOperation operation) {
        Bucket bucket = buckets.get(new Key(ip, operation), key -> newBucket(operation));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return new Decision(true, 0);
        }
        long seconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill() + 999_999_999L));
        return new Decision(false, seconds);
    }

    private Bucket newBucket(RateLimitedOperation operation) {
        int perMinute = properties.perMinute(operation);
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(perMinute).refillIntervally(perMinute, Duration.ofMinutes(1)))
                .withCustomTimePrecision(timeMeter)
                .build();
    }
}
