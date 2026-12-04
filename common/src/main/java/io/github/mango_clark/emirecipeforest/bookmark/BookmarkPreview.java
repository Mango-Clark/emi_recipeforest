package io.github.mango_clark.emirecipeforest.bookmark;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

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
    private static final Map<String, List<EmiStack>> SEARCHES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<List<RootSnapshot>, List<EmiStack>> FORESTS = new WeakHashMap<>();
    private static List<? extends EmiIngredient> source;
    private static Set<EmiStack> bakedStacks;

    private BookmarkPreview() {
    }

    /** Clears search results when EMI rebuilds its search data. */
    public static void clear() {
        invalidateSearch();
        FORESTS.clear();
    }

    /** Clears searches after EMI repopulates a sidebar whose contents may have changed. */
    public static void invalidateSearch() {
        SEARCHES.clear();
        source = null;
        bakedStacks = null;
    }

    /** Clears Favorites previews before EMI changes the backing contents of its sidebar view. */
    public static void invalidateFavoritesSearch() {
        if (source != null && source == EmiSidebars.getStacks(SidebarType.FAVORITES)) {
            invalidateSearch();
        }
    }

    /** Returns matches in the same source order as restoring the saved search. */
    public static List<EmiStack> search(String query) {
        SidebarPanel panel = EmiScreenManager.getSearchPanel();
        List<? extends EmiIngredient> currentSource = panel != null && panel.supportsType(EmiConfig.searchSidebarFocus)
                ? EmiSidebars.getStacks(EmiConfig.searchSidebarFocus) : EmiScreenManager.getSearchSource();
        if (currentSource == null) {
            invalidateSearch();
            return List.of();
        }
        if (source != currentSource || bakedStacks != EmiSearch.bakedStacks) {
            invalidateSearch();
            source = currentSource;
            bakedStacks = EmiSearch.bakedStacks;
        }
        if (bakedStacks == null) {
            return List.of();
        }
        List<EmiStack> cached = SEARCHES.get(query);
        if (cached != null) {
            return cached;
        }
        EmiSearch.CompiledQuery compiled = new EmiSearch.CompiledQuery(query);
        List<EmiStack> matches = new ArrayList<>();
        for (EmiIngredient ingredient : currentSource) {
            List<EmiStack> stacks = ingredient.getEmiStacks();
            if (compiled.isEmpty()) {
                matches.addAll(stacks);
            } else if (stacks.size() == 1 && compiled.test(stacks.getFirst())) {
                matches.add(stacks.getFirst());
            }
        }
        List<EmiStack> result = List.copyOf(matches);
        SEARCHES.put(query, result);
        if (SEARCHES.size() > MAX_CACHED_SEARCHES) {
            SEARCHES.remove(SEARCHES.keySet().iterator().next());
        }
        return result;
    }

    /** Returns the surviving saved goal outputs in root order. */
    public static List<EmiStack> forest(List<RootSnapshot> roots) {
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
