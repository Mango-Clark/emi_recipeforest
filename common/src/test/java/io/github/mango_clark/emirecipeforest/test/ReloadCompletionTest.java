package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.github.mango_clark.emirecipeforest.forest.ReloadCompletion;

class ReloadCompletionTest {
    @Test
    void waitsForWorkerToFinishAndCoalescesRequests() {
        ReloadCompletion completion = new ReloadCompletion();
        AtomicInteger refreshed = new AtomicInteger();
        completion.request();
        completion.request();
        completion.consume(() -> false, refreshed::incrementAndGet);
        assertEquals(0, refreshed.get());
        completion.consume(() -> true, refreshed::incrementAndGet);
        completion.consume(() -> true, refreshed::incrementAndGet);
        assertEquals(1, refreshed.get());
        completion.request();
        completion.consume(() -> true, refreshed::incrementAndGet);
        assertEquals(2, refreshed.get());
    }
    @Test
    void requestDuringReadinessCheckIsNotLost() {
        ReloadCompletion completion = new ReloadCompletion();
        AtomicInteger refreshed = new AtomicInteger();
        completion.request();
        completion.consume(() -> {
            completion.request();
            return true;
        }, refreshed::incrementAndGet);
        completion.consume(() -> true, refreshed::incrementAndGet);
        assertEquals(2, refreshed.get());
    }
}
