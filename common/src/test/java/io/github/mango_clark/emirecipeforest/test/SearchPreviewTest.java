package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class SearchPreviewTest {
    @Test
    void favoritesChangesDiscardAnInFlightPreviewWithoutCopyingPerFrame() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Object oldStack = runtime.stack("old", 1);
            Object newStack = runtime.stack("new", 1);
            var source = runtime.type("dev.emi.emi.screen.EmiScreenManager").getField("searchSource");
            var copies = new java.util.concurrent.atomic.AtomicInteger();
            List<Object> favorites = new ArrayList<>() {
                @Override
                public Object[] toArray() {
                    copies.incrementAndGet();
                    return super.toArray();
                }
            };
            favorites.add(oldStack);
            favorites.add(runtime.stack("old-second", 1));
            source.set(null, favorites);
            runtime.type("dev.emi.emi.runtime.EmiSidebars").getField("favorites").set(null, favorites);
            Class<?> search = runtime.type("dev.emi.emi.search.EmiSearch");
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch proceed = new CountDownLatch(1);
            search.getField("entered").set(null, entered);
            search.getField("proceed").set(null, proceed);
            var preview = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                    .getMethod("search", String.class);
            try {
                assertTrue(((List<?>) preview.invoke(null, "query")).isEmpty());
                advanceFrame(runtime);
                assertTrue(entered.await(1, TimeUnit.SECONDS));
                assertEquals(1, copies.get());
                favorites.clear();
                favorites.add(newStack);
                preview.getDeclaringClass().getMethod("invalidateFavoritesSearch").invoke(null);
                assertTrue(((List<?>) preview.invoke(null, "query")).isEmpty());
                proceed.countDown();
                List<?> result = List.of();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (result.isEmpty() && System.nanoTime() < deadline) {
                    advanceFrame(runtime);
                    result = (List<?>) preview.invoke(null, "query");
                    if (result.isEmpty()) Thread.sleep(10);
                }
                assertEquals(List.of(newStack), result);
                assertEquals(2, copies.get());
            } finally {
                proceed.countDown();
            }
        }
    }

    @Test
    void failedSearchRetriesWithTheSameSource() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Object stack = runtime.stack("retry", 1);
            runtime.type("dev.emi.emi.screen.EmiScreenManager").getField("searchSource").set(null, List.of(stack));
            Class<?> search = runtime.type("dev.emi.emi.search.EmiSearch");
            var failNext = (java.util.concurrent.atomic.AtomicBoolean) search.getField("failNext").get(null);
            failNext.set(true);
            var calls = (java.util.concurrent.atomic.AtomicInteger) search.getField("calls").get(null);
            var preview = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                    .getMethod("search", String.class);
            List<?> result = List.of();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (result.isEmpty() && System.nanoTime() < deadline) {
                advanceFrame(runtime);
                result = (List<?>) preview.invoke(null, "query");
                if (result.isEmpty()) Thread.sleep(10);
            }
            assertEquals(List.of(stack), result);
            assertEquals(2, calls.get());
        }
    }

    @Test
    void scansBeyondTheOldLimitInOrderAcrossFrames() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            List<Object> stacks = new ArrayList<>();
            for (int i = 0; i < 3000; i++) stacks.add(runtime.stack("item" + i, 1));
            runtime.type("dev.emi.emi.screen.EmiScreenManager").getField("searchSource").set(null, stacks);
            Class<?> search = runtime.type("dev.emi.emi.search.EmiSearch");
            search.getField("matchAfter").setInt(null, 2500);
            var calls = (java.util.concurrent.atomic.AtomicInteger) search.getField("calls").get(null);
            var preview = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                    .getMethod("searchTooltip", String.class);
            assertTrue(((List<?>) preview.invoke(null, "query")).isEmpty());
            var input = preview.getDeclaringClass().getDeclaredField("searchInput");
            input.setAccessible(true);
            assertSame(stacks, input.get(null));
            advanceFrame(runtime);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (calls.get() < 256 && System.nanoTime() < deadline) Thread.sleep(1);
            assertEquals(256, calls.get());
            List<?> result = List.of();
            while (result.isEmpty() && System.nanoTime() < deadline) {
                advanceFrame(runtime);
                result = (List<?>) preview.invoke(null, "query");
                Thread.sleep(2);
            }
            assertEquals(stacks.subList(2500, 2563), result);
        }
    }

    private static void advanceFrame(IsolatedEmiRuntime runtime) throws Exception {
        runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                .getMethod("advanceSearchFrame").invoke(null);
    }

    @Test
    void slowSearchDoesNotBlockCallerAndLimitsResults() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            List<Object> stacks = new ArrayList<>();
            for (int i = 0; i < 100; i++) stacks.add(runtime.stack("item" + i, 1));
            runtime.type("dev.emi.emi.screen.EmiScreenManager").getField("searchSource").set(null, stacks);
            Class<?> search = runtime.type("dev.emi.emi.search.EmiSearch");
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch proceed = new CountDownLatch(1);
            search.getField("entered").set(null, entered);
            search.getField("proceed").set(null, proceed);
            var preview = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                    .getMethod("search", String.class);
            var executor = Executors.newSingleThreadExecutor();
            try {
                var initial = executor.submit(() -> (List<?>) preview.invoke(null, "query"));
                assertTrue(initial.get(1, TimeUnit.SECONDS).isEmpty());
                advanceFrame(runtime);
                assertTrue(entered.await(1, TimeUnit.SECONDS));
                proceed.countDown();
                List<?> result = List.of();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (result.isEmpty() && System.nanoTime() < deadline) {
                    advanceFrame(runtime);
                    result = (List<?>) preview.invoke(null, "query");
                    if (result.isEmpty()) Thread.sleep(10);
                }
                assertEquals(1, result.size());
                var tooltip = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview")
                        .getMethod("searchTooltip", String.class);
                List<?> tooltipResult = List.of();
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (tooltipResult.isEmpty() && System.nanoTime() < deadline) {
                    advanceFrame(runtime);
                    tooltipResult = (List<?>) tooltip.invoke(null, "query");
                    if (tooltipResult.isEmpty()) Thread.sleep(10);
                }
                assertEquals(63, tooltipResult.size());
                assertEquals(result.get(0), tooltipResult.get(0));
            } finally {
                proceed.countDown();
                executor.shutdownNow();
            }
        }
    }
}
