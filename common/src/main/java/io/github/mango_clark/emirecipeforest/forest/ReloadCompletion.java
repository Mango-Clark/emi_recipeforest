package io.github.mango_clark.emirecipeforest.forest;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Defers reload work until EMI's worker has actually stopped. */
public final class ReloadCompletion {
    /** Shared client reload queue. */
    public static final ReloadCompletion CLIENT = new ReloadCompletion();
    private final AtomicBoolean pending = new AtomicBoolean();

    /** Requests a refresh after the current worker returns. */
    public void request() {
        pending.set(true);
    }

    /** Runs at most one pending refresh when EMI is ready. */
    public void consume(BooleanSupplier ready, Runnable refresh) {
        if (pending.get() && ready.getAsBoolean() && pending.compareAndSet(true, false)) {
            refresh.run();
        }
    }
}
