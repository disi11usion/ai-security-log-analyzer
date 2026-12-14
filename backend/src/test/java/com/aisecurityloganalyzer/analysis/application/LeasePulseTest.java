package com.aisecurityloganalyzer.analysis.application;

import org.junit.jupiter.api.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class LeasePulseTest {
    @Test void heartbeatRenewsDuringSlowWorkAndStopsOnOwnershipLoss() throws Exception {
        var calls = new AtomicInteger();
        var renewed = new CountDownLatch(1);
        try (var pulse = new LeasePulse(() -> {
            if (calls.incrementAndGet() == 1) {
                renewed.countDown();
                return true;
            }
            return false;
        }, 20)) {
            try {
                new CountDownLatch(1).await(2, TimeUnit.SECONDS);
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

    @Test void closeDuringRenewalCannotInterruptOwnerAfterClose() throws Exception {
        var entered = new CountDownLatch(1);
        var pulse = new LeasePulse(() -> {
            entered.countDown();
            try {
                new CountDownLatch(1).await(3, TimeUnit.SECONDS);
            } catch (InterruptedException stop) {
                Thread.currentThread().interrupt();
            }
            return false;
        }, 1);
        try (pulse) {
            assertTrue(entered.await(2, TimeUnit.SECONDS));
        }
        assertFalse(pulse.alive());
        assertFalse(Thread.currentThread().isInterrupted());
        assertThrows(LeasePulse.Lost.class, pulse::checkpoint);
    }

    @Test void finishIsTerminalAndClosePreservesInterruption() {
        var pulse = new LeasePulse(() -> true);
        pulse.finish();
        assertFalse(pulse.alive());
        assertThrows(LeasePulse.Lost.class, pulse::checkpoint);
        var cancelled = new LeasePulse(() -> true);
        Thread.currentThread().interrupt();
        try {
            cancelled.close();
            assertTrue(Thread.currentThread().isInterrupted());
            assertFalse(cancelled.alive());
        } finally {
            Thread.interrupted();
        }
    }
}
