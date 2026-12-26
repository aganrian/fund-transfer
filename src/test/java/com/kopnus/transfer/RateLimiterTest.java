package com.kopnus.transfer;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    @Test
    void blocksWhenEmptyAndRefills() {
        var now = new AtomicLong();
        var limiter = new RateLimiter(2, 60, now::get);
        assertTrue(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("a"));
        assertFalse(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("b"));
        now.addAndGet(1_000_000_000L);
        assertTrue(limiter.tryAcquire("a"));
    }
}
