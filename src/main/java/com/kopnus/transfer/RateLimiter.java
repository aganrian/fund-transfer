package com.kopnus.transfer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Token bucket in-memory (per instance). */
@Component
class RateLimiter {
    private record Bucket(double tokens, long updatedAt, boolean allowed) {
    }

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int capacity;
    private final double tokensPerNano;
    private final LongSupplier clock;

    @Autowired
    RateLimiter(@Value("${app.rate-limit.capacity}") int capacity,
                @Value("${app.rate-limit.per-minute}") int perMinute) {
        this(capacity, perMinute, System::nanoTime);
    }

    RateLimiter(int capacity, int perMinute, LongSupplier clock) {
        this.capacity = capacity;
        this.tokensPerNano = perMinute / 60e9;
        this.clock = clock;
    }

    boolean tryAcquire(String key) {
        long now = clock.getAsLong();
        return buckets.compute(key, (k, old) -> {
            double tokens = old == null ? capacity
                    : Math.min(capacity, old.tokens() + (now - old.updatedAt()) * tokensPerNano);
            return tokens >= 1 ? new Bucket(tokens - 1, now, true) : new Bucket(tokens, now, false);
        }).allowed();
    }
}
