package com.aisecurityloganalyzer.analysis.application;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LeasePulseTest {
    @Test void heartbeatRenewsDuringSlowWorkAndStopsOnOwnershipLoss() throws Exception {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var renewed = new java.util.concurrent.CountDownLatch(1);
        try (var pulse = new LeasePulse(() -> {
            if (calls.incrementAndGet() == 1) {
                renewed.countDown();
                return true;
            }
            return false;
        }, 20)) {
            try {
                Thread.sleep(2000);
                fail("lost lease must interrupt work");
            } catch (InterruptedException expected) {
                assertEquals(0, renewed.getCount());
                assertThrows(LeasePulse.Lost.class, pulse::finish);
                assertEquals(2, calls.get());
            }
        }
    }

    @Test void failsClosed() {
        try (var pulse = new LeasePulse(() -> { throw new IllegalStateException(); })) {
            assertThrows(LeasePulse.Lost.class,pulse::checkpoint);
            assertThrows(LeasePulse.Lost.class,pulse::finish);
        }
    }
}
