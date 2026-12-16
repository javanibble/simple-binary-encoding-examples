package com.javanibble.module_11.support;

import java.lang.management.ManagementFactory;

import com.sun.management.ThreadMXBean;

/**
 * Measures how many bytes of heap the current thread allocates while running some code.
 * <p>
 * It uses the HotSpot {@code ThreadMXBean}, which counts every allocation the thread makes. The first rounds of
 * new code also pay for one-off work such as class loading and JIT profiling, so the code is measured over several
 * rounds and the lowest count is returned: zero means the code itself allocates nothing (Module 11.4).
 */
public final class Allocations {

    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final int ROUNDS = 5;

    private Allocations() {
    }

    /** Runs the action {@code times} times per round and returns the fewest bytes any round allocated. */
    public static long bytesAllocatedBy(Runnable action, int times) {
        long fewest = Long.MAX_VALUE;
        for (int round = 0; round < ROUNDS; round++) {
            long before = THREADS.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < times; i++) {
                action.run();
            }
            fewest = Math.min(fewest, THREADS.getCurrentThreadAllocatedBytes() - before);
        }
        return fewest;
    }
}
