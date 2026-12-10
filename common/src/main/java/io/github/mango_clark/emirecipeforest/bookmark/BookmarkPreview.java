package io.github.mango_clark.emirecipeforest.bookmark;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.config.EmiConfig;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiSidebars;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.EmiScreenManager.SidebarPanel;
import dev.emi.emi.search.EmiSearch;
import io.github.mango_clark.emirecipeforest.Constants;
import io.github.mango_clark.emirecipeforest.forest.RootSnapshot;

/** Resolves bookmark previews without changing the current EMI search or forest. */
public final class BookmarkPreview {
    private static final int MAX_CACHED_SEARCHES = 128;
    private static final int SEARCHES_PER_FRAME = 256;
    private static final Semaphore SEARCH_FRAME = new Semaphore(0);
    private static final AtomicLong SEARCH_GENERATION = new AtomicLong();
    private static final int MAX_SEARCH_RESULTS = 63;
    private static final ThreadPoolExecutor SEARCH_WORKER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32), task -> {
                Thread thread = new Thread(task, "RecipeForest search preview");
                thread.setDaemon(true);
                return thread;
            });
    private static final Map<SearchKey, CompletableFuture<List<EmiStack>>> SEARCHES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<List<RootSnapshot>, List<EmiStack>> FORESTS = new WeakHashMap<>();
    private static List<? extends EmiIngredient> source;
    private static List<? extends EmiIngredient> searchInput;
    private static boolean loggedSearchFailure;
    private static Set<EmiStack> bakedStacks;

    private BookmarkPreview() {
    }

    /** Clears search results when EMI rebuilds its search data. */
    public static synchronized void clear() {
        invalidateSearch();
        FORESTS.clear();
    }

    /** Clears searches after EMI repopulates a sidebar whose contents may have changed. */
    public static synchronized void invalidateSearch() {
        SEARCH_GENERATION.incrementAndGet();
        SEARCHES.clear();
        SEARCH_WORKER.getQueue().clear();
        source = null;
        searchInput = null;
        loggedSearchFailure = false;
        bakedStacks = null;
    }

    /** Clears Favorites previews before EMI changes the backing contents of its sidebar view. */
    public static synchronized void invalidateFavoritesSearch() {
        if (source != null && source == EmiSidebars.getStacks(SidebarType.FAVORITES)) {
            invalidateSearch();
        }
    }

    /** Allows one bounded batch of preview searches for this rendered frame. */
    public static void advanceSearchFrame() {
        if (SEARCH_FRAME.availablePermits() == 0) SEARCH_FRAME.release();
    }

    /** Returns matches in the same source order as restoring the saved search. */
    public static List<EmiStack> search(String query) {
        return search(query, 1);
    }

    /** Returns up to 63 ordered results for a bookmark tooltip. */
    public static List<EmiStack> searchTooltip(String query) {
        return search(query, MAX_SEARCH_RESULTS);
    }

    private static synchronized List<EmiStack> search(String query, int limit) {
        SidebarPanel panel = EmiScreenManager.getSearchPanel();
        List<? extends EmiIngredient> currentSource = panel != null && panel.supportsType(EmiConfig.searchSidebarFocus)
                ? EmiSidebars.getStacks(EmiConfig.searchSidebarFocus) : EmiScreenManager.getSearchSource();
        if (currentSource == null) {
            invalidateSearch();
            return List.of();
        }
        if (source != currentSource || bakedStacks != EmiSearch.bakedStacks) {
            invalidateSearch();
            boolean mutable = currentSource == EmiSidebars.getStacks(SidebarType.FAVORITES)
                    || currentSource == EmiSidebars.getStacks(SidebarType.LOOKUP_HISTORY)
                    || currentSource == EmiSidebars.getStacks(SidebarType.CRAFT_HISTORY);
            searchInput = mutable ? List.copyOf(currentSource) : currentSource;
            source = currentSource;
            bakedStacks = EmiSearch.bakedStacks;
        }
        if (bakedStacks == null) {
            return List.of();
        }
        SearchKey key = new SearchKey(query, limit);
        CompletableFuture<List<EmiStack>> cached = SEARCHES.get(key);
        if (cached != null) {
            if (!cached.isDone()) return List.of();
            try {
                return cached.join();
            } catch (CompletionException exception) {
                SEARCHES.remove(key, cached);
                if (!loggedSearchFailure) {
                    loggedSearchFailure = true;
                    Constants.LOG.warn("Could not calculate a RecipeForest search bookmark preview", exception.getCause());
                }
            }
        }
        try {
            long generation = SEARCH_GENERATION.get();
            List<? extends EmiIngredient> input = searchInput;
            cached = CompletableFuture.supplyAsync(() -> calculateSearch(query, input, limit, generation), SEARCH_WORKER);
        } catch (RejectedExecutionException exception) {
            return List.of();
        }
        SEARCHES.put(key, cached);
        if (SEARCHES.size() > MAX_CACHED_SEARCHES) {
            SEARCHES.remove(SEARCHES.keySet().iterator().next());
        }
        return List.of();
    }

    private static List<EmiStack> calculateSearch(String query, List<? extends EmiIngredient> ingredients, int limit, long generation) {
        EmiSearch.CompiledQuery compiled = new EmiSearch.CompiledQuery(query);
        List<EmiStack> matches = new ArrayList<>();
        for (int i = 0; i < ingredients.size(); i++) {
            if (i % SEARCHES_PER_FRAME == 0) {
                try {
                    SEARCH_FRAME.acquire();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return List.of();
                }
            }
            if (generation != SEARCH_GENERATION.get()) return List.of();
            List<EmiStack> stacks = ingredients.get(i).getEmiStacks();
            if (compiled.isEmpty()) {
                for (EmiStack stack : stacks) {
                    matches.add(stack);
                    if (matches.size() == limit) return List.copyOf(matches);
                }
            } else if (stacks.size() == 1 && compiled.test(stacks.getFirst())) {
                matches.add(stacks.getFirst());
                if (matches.size() == limit) break;
            }
        }
        return List.copyOf(matches);
    }

    private record SearchKey(String query, int limit) {
    }

    /** Returns the surviving saved goal outputs in root order. */
    public static synchronized List<EmiStack> forest(List<RootSnapshot> roots) {
        List<EmiStack> cached = FORESTS.get(roots);
        if (cached != null) {
            return cached;
        }
        List<EmiStack> outputs = new ArrayList<>(roots.size());
        for (RootSnapshot root : roots) {
            try {
                EmiStack output = root.previewOutput();
                if (!output.isEmpty()) {
                    outputs.add(output);
                }
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Could not resolve preview for RecipeForest root '{}'", root.recipeId(), exception);
            }
        }
        List<EmiStack> result = List.copyOf(outputs);
        FORESTS.put(roots, result);
        return result;
    }
}
