package io.github.mango_clark.emirecipeforest.forest;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/** Defers reload work until EMI's worker has actually stopped. */
public final class ReloadCompletion {
    /** Shared client reload queue. */
    public static final ReloadCompletion CLIENT = new ReloadCompletion();
    private final AtomicLong requested = new AtomicLong();
    private long completed;

    /** Requests a refresh after the current worker returns. */
    public void request() {
        requested.incrementAndGet();
    }

    /** Runs at most one pending refresh when EMI is ready. */
    public void consume(BooleanSupplier ready, Runnable refresh) {
        long sequence = requested.get();
        if (sequence != completed && ready.getAsBoolean()) {
            completed = sequence;
            refresh.run();
        }
    }
}
